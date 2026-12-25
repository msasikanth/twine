/*
 * Copyright 2026 Sasikanth Miriyampalli
 *
 * Licensed under the GPL, Version 3.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.gnu.org/licenses/gpl-3.0.en.html
 *
 */

package dev.sasikanth.rss.reader.data.database

import app.cash.sqldelight.Query
import app.cash.sqldelight.db.AfterVersion
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.ConnectionManager
import app.cash.sqldelight.driver.jdbc.JdbcDriver
import dev.sasikanth.rss.reader.di.scopes.AppScope
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.util.Properties
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.atomic.AtomicInteger
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
actual class DriverFactory(private val codeMigrations: Array<AfterVersion>) {

  actual fun createDriver(): SqlDriver {
    useBundledSqliteNativeLibrary()

    val databasePath = File(System.getProperty("user.home"), ".twine/${DB_NAME}")
    databasePath.parentFile.mkdirs()

    val url = "jdbc:sqlite:${databasePath.absolutePath}"
    val existedBefore = databasePath.exists() && databasePath.length() > 0L

    val driver = PooledSqliteDriver(url = url)

    if (existedBefore && readUserVersion(driver) == 0L) {
      driver.close()
      val backupPath = File(databasePath.parentFile, "$DB_NAME.bak")
      backupPath.delete()
      databasePath.renameTo(backupPath)
      File("${databasePath.absolutePath}-wal").delete()
      File("${databasePath.absolutePath}-shm").delete()
      val freshDriver = PooledSqliteDriver(url = url)
      initializeSchema(freshDriver, existedBefore = false)
      return freshDriver
    }

    initializeSchema(driver, existedBefore = existedBefore)
    return driver
  }

  private fun initializeSchema(driver: PooledSqliteDriver, existedBefore: Boolean) {
    val currentVersion = if (existedBefore) readUserVersion(driver) else 0L
    val schemaVersion = ReaderDatabase.Schema.version
    if (currentVersion == 0L) {
      driver.execute(null, "PRAGMA auto_vacuum = INCREMENTAL;", 0)
      ReaderDatabase.Schema.create(driver)
      driver.execute(null, "PRAGMA user_version = $schemaVersion;", 0)
    } else if (currentVersion < schemaVersion) {
      ReaderDatabase.Schema.migrate(
        driver = driver,
        oldVersion = currentVersion,
        newVersion = schemaVersion,
        callbacks = codeMigrations,
      )
      driver.execute(null, "PRAGMA user_version = $schemaVersion;", 0)
    }
    driver.execute(null, "PRAGMA optimize = 0x10002;", 0)
  }

  // Without this sqlite-jdbc unpacks its native library into a temp directory and loads it
  // from there, which macOS refuses for a sandboxed App Store build. The packaged app ships a
  // signed copy in its resources; outside a package the property is absent and the default
  // extraction path is used.
  private fun useBundledSqliteNativeLibrary() {
    val resourcesDir = System.getProperty("compose.application.resources.dir") ?: return
    val library = File(resourcesDir, SQLITE_LIBRARY_NAME)
    if (!library.exists()) return

    System.setProperty("org.sqlite.lib.path", resourcesDir)
    System.setProperty("org.sqlite.lib.name", SQLITE_LIBRARY_NAME)
  }

  private fun readUserVersion(driver: SqlDriver): Long {
    return driver
      .executeQuery(
        identifier = null,
        sql = "PRAGMA user_version",
        mapper = { cursor ->
          QueryResult.Value(if (cursor.next().value) cursor.getLong(0) else null)
        },
        parameters = 0,
        binders = null,
      )
      .value ?: 0L
  }

  private companion object {
    const val SQLITE_LIBRARY_NAME = "libsqlitejdbc.dylib"
  }
}

internal class PooledSqliteDriver(
  private val url: String,
  private val properties: Properties = Properties(),
  private val maxPoolSize: Int = DEFAULT_MAX_POOL_SIZE,
) : JdbcDriver() {

  private val idleConnections = ArrayBlockingQueue<Connection>(maxPoolSize)
  private val allConnections = mutableListOf<Connection>()
  private val createdCount = AtomicInteger(0)
  private val transactions = ThreadLocal<ConnectionManager.Transaction>()
  private val listeners = linkedMapOf<String, MutableSet<Query.Listener>>()
  @Volatile private var closed = false

  override var transaction: ConnectionManager.Transaction?
    get() = transactions.get()
    set(value) {
      transactions.set(value)
    }

  override fun getConnection(): Connection {
    val activeTx = transactions.get()
    if (activeTx != null) {
      return activeTx.connection
    }
    return borrowConnection()
  }

  override fun closeConnection(connection: Connection) {
    if (transactions.get()?.connection === connection) return
    returnConnection(connection)
  }

  override fun Connection.beginTransaction() {
    try {
      createStatement().use { it.execute("BEGIN IMMEDIATE TRANSACTION") }
    } catch (t: Throwable) {
      transactions.set(null)
      returnConnection(this)
      throw t
    }
  }

  override fun Connection.endTransaction() {
    var shouldDestroy = false
    try {
      createStatement().use { it.execute("END TRANSACTION") }
    } catch (t: Throwable) {
      runCatching { createStatement().use { it.execute("ROLLBACK TRANSACTION") } }
        .onFailure { shouldDestroy = true }
      throw t
    } finally {
      if (shouldDestroy) {
        destroyConnection(this)
      } else {
        returnConnection(this)
      }
    }
  }

  override fun Connection.rollbackTransaction() {
    try {
      createStatement().use { it.execute("ROLLBACK TRANSACTION") }
    } finally {
      returnConnection(this)
    }
  }

  override fun addListener(vararg queryKeys: String, listener: Query.Listener) {
    synchronized(listeners) {
      queryKeys.forEach { listeners.getOrPut(it) { linkedSetOf() }.add(listener) }
    }
  }

  override fun removeListener(vararg queryKeys: String, listener: Query.Listener) {
    synchronized(listeners) {
      queryKeys.forEach { key ->
        listeners[key]?.let {
          it.remove(listener)
          if (it.isEmpty()) listeners.remove(key)
        }
      }
    }
  }

  override fun notifyListeners(vararg queryKeys: String) {
    val listenersToNotify =
      synchronized(listeners) {
        buildSet { queryKeys.forEach { key -> listeners[key]?.let(::addAll) } }
      }
    listenersToNotify.forEach(Query.Listener::queryResultsChanged)
  }

  override fun close() {
    closed = true
    synchronized(allConnections) {
      allConnections
        .firstOrNull { !it.isClosed }
        ?.let { connection ->
          runCatching { connection.createStatement().use { it.execute("PRAGMA optimize;") } }
        }
      allConnections.forEach { connection -> runCatching { connection.close() } }
      allConnections.clear()
      idleConnections.clear()
    }
  }

  private fun borrowConnection(): Connection {
    while (true) {
      check(!closed) { "PooledSqliteDriver is closed" }
      val idle = idleConnections.poll()
      if (idle != null) {
        if (!idle.isClosed) return idle
        destroyConnection(idle)
        continue
      }

      val current = createdCount.get()
      if (current < maxPoolSize) {
        if (createdCount.compareAndSet(current, current + 1)) {
          return openNewConnection()
        }
      } else {
        val connection = idleConnections.take()
        if (!connection.isClosed) return connection
        destroyConnection(connection)
      }
    }
  }

  private fun openNewConnection(): Connection {
    val connection =
      try {
        DriverManager.getConnection(url, properties).also { conn ->
          conn.createStatement().use { stmt ->
            stmt.execute("PRAGMA auto_vacuum = INCREMENTAL;")
            stmt.execute("PRAGMA foreign_keys = ON;")
            stmt.execute("PRAGMA journal_mode = WAL;")
            stmt.execute("PRAGMA synchronous = NORMAL;")
            stmt.execute("PRAGMA temp_store = MEMORY;")
            stmt.execute("PRAGMA busy_timeout = 5000;")
            stmt.execute("PRAGMA cache_size = -8000;")
            stmt.execute("PRAGMA optimize = 0x10002;")
          }
        }
      } catch (t: Throwable) {
        createdCount.decrementAndGet()
        throw t
      }
    synchronized(allConnections) {
      if (closed) {
        runCatching { connection.close() }
        createdCount.decrementAndGet()
        throw IllegalStateException("PooledSqliteDriver is closed")
      }
      allConnections.add(connection)
    }
    return connection
  }

  private fun returnConnection(connection: Connection) {
    if (closed || connection.isClosed) {
      destroyConnection(connection)
      return
    }
    if (!idleConnections.offer(connection)) {
      destroyConnection(connection)
    }
  }

  private fun destroyConnection(connection: Connection) {
    val removed = synchronized(allConnections) { allConnections.remove(connection) }
    if (removed) {
      createdCount.decrementAndGet()
    }
    runCatching { connection.close() }
  }

  private companion object {
    const val DEFAULT_MAX_POOL_SIZE = 5
  }
}
