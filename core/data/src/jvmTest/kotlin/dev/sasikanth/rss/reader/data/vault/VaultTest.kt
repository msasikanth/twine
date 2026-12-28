// SPDX-License-Identifier: GPL-3.0
package dev.sasikanth.rss.reader.data.vault

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.data.database.BlockedWord
import dev.sasikanth.rss.reader.data.database.BlockedWordsQueries
import dev.sasikanth.rss.reader.data.database.FeedGroupFeedQueries
import dev.sasikanth.rss.reader.data.database.Post
import dev.sasikanth.rss.reader.data.database.PostQueries
import dev.sasikanth.rss.reader.data.database.PostSearchFTSQueries
import dev.sasikanth.rss.reader.data.database.adapter.DateAdapter
import dev.sasikanth.rss.reader.data.database.adapter.PostFlagsAdapter
import dev.sasikanth.rss.reader.data.repository.BlockedWordsEvaluator
import dev.sasikanth.rss.reader.data.security.SecureStorage
import java.io.File
import java.io.IOException
import java.util.Base64
import java.util.zip.GZIPInputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate

class VaultTest {
  private val code = VaultCipher.generate()
  private val cipher = VaultCipher(code)
  private val box = MemoryBox()

  private class MemoryBox : Mailbox {
    val files = linkedMapOf<String, ByteArray>()
    var puts = 0
    var gets = 0
    var lists = 0
    var onPut: (String) -> Unit = {}
    var error: VaultError? = null

    override fun create() {
      check(files.isEmpty())
    }

    override fun put(name: String, bytes: ByteArray) {
      check(name !in files)
      files[name] = bytes.copyOf()
      puts++
      onPut(name)
    }

    override fun get(name: String): ByteArray {
      gets++
      return files.getValue(name).copyOf()
    }

    override fun list(): List<String> {
      lists++
      error?.let { throw it }
      return files.keys.toList()
    }

    override fun remove(name: String) {
      files.remove(name)
    }
  }

  private inner class Device : AutoCloseable {
    val db = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    val store = VaultStore(db)
    val protocol = VaultProtocol(store, cipher, box)

    fun sql(s: String) {
      db.execute(null, s, 0).value
    }

    fun value(s: String) =
      db
        .executeQuery(
          null,
          s,
          { c -> QueryResult.Value(if (c.next().value) c.getString(0) else null) },
          0,
        )
        .value

    init {
      sql("PRAGMA foreign_keys=ON")
      val dir = File("src/commonMain/sqldelight/dev/sasikanth/rss/reader/data/database")
      for (name in listOf("User", "Feed", "FeedGroup", "FeedGroupFeed", "PostContent", "Post")) {
        val source = File(dir, "$name.sq").readText()
        val ddl =
          Regex("""CREATE TABLE [^;]+;""")
            .find(source)!!
            .value
            .replace(Regex(""" AS (Instant|Boolean|Set<PostFlag>|ServiceType)"""), "")
        sql(ddl)
        Regex("""(?s)CREATE TRIGGER .*?\nEND;""").findAll(source).forEach { sql(it.value) }
      }
    }

    fun seed() {
      sql(
        "INSERT INTO feed(id,name,icon,description,link,homepageLink,createdAt) VALUES('f','Science','','RSS','https://example.org/rss','https://example.org',23)"
      )
      sql("INSERT INTO feedGroup(id,name,createdAt,updatedAt) VALUES('g','Daily',1,1)")
      sql("INSERT OR REPLACE INTO feedGroupFeed(feedGroupId,feedId) VALUES('g','f')")
      post()
      sql("INSERT INTO postContent(id,articleContent,createdAt) VALUES('a','PRIVATE BODY',1)")
    }

    fun post() {
      sql(
        "INSERT INTO post(id,sourceId,title,description,postDate,createdAt,updatedAt,syncedAt,link) VALUES('a','f','Science news','Summary',${System.currentTimeMillis()},1,2,3,'https://example.org/news')"
      )
    }

    fun link(new: Boolean, localStore: VaultStore = store) {
      val exchange = VaultProtocol(localStore, cipher, box)
      exchange.verify(new)
      localStore.attach(cipher.id, !new)
      exchange.sync()
    }

    fun flag() = value("SELECT flags FROM post WHERE id='a'")

    override fun close() = db.close()
  }

  private inline fun paired(test: (Device, Device) -> Unit) {
    Device().use { phone ->
      Device().use { desktop ->
        phone.seed()
        phone.link(true)
        desktop.link(false)
        test(phone, desktop)
      }
    }
  }

  @Test
  fun readsIndependentPythonAesGcmFixture() {
    // Public test key and IV are ascending bytes. Fixture sealed with Python cryptography AESGCM.
    val code = "tw1-0123456789abcdef0123456789abcdef-AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"
    val bytes =
      Base64.getDecoder()
        .decode(
          "AAECAwQFBgcICQoLWIneG8XlwhuPQryifiUzOMsbzBpaV3c1dTbNK9EiVpoyFK7sJsW/j3Skf+tI82D/cjUp8HZ7Tbu3x9A="
        )
    assertEquals("twine encrypted sync v1", VaultCipher(code).open("header.bin", bytes))
  }

  @Test
  fun bulkReadAndBulkUndo() = paired { a, b ->
    a.sql(
      """WITH RECURSIVE seq(i) AS (SELECT 1 UNION ALL SELECT i+1 FROM seq WHERE i<500)
      INSERT INTO post(id,sourceId,title,description,postDate,createdAt,updatedAt,syncedAt,link)
      SELECT 'item-'||i,'f','Science '||i,'',${System.currentTimeMillis()},1,1,1,'https://example.org/'||i FROM seq"""
    )
    a.sql("UPDATE post SET flags=flags|2")
    a.protocol.sync()
    b.protocol.sync()
    assertEquals("501", b.value("SELECT COUNT(*) FROM post WHERE flags&2"))
    b.sql("UPDATE post SET flags=flags&~2")
    b.protocol.sync()
    a.protocol.sync()
    assertEquals("0", a.value("SELECT COUNT(*) FROM post WHERE flags&2"))
    assertTrue(a.store.dirty().isEmpty())
  }

  @Test
  fun encryptionAndAuthentication() {
    val text = "🗞️ private"
    val bytes = cipher.seal("a", text)
    assertEquals(text, cipher.open("a", bytes))
    assertFailsWith<VaultError> { cipher.open("b", bytes) }
    val wrong = VaultCipher(code.take(37) + VaultCipher.generate().drop(37))
    assertFailsWith<VaultError> { wrong.open("a", bytes) }
    val wrongId = VaultCipher(VaultCipher.generate().take(37) + code.drop(37))
    assertFailsWith<VaultError> { wrongId.open("a", bytes) }
    val rawKey = Base64.getUrlDecoder().decode(code.drop(37))
    val direct = Cipher.getInstance("AES/GCM/NoPadding")
    direct.init(
      Cipher.DECRYPT_MODE,
      SecretKeySpec(rawKey, "AES"),
      GCMParameterSpec(128, bytes.copyOf(12)),
    )
    direct.updateAAD("twine/v1/${cipher.id}/a".encodeToByteArray())
    assertEquals(
      text,
      GZIPInputStream(direct.doFinal(bytes, 12, bytes.size - 12).inputStream())
        .use { it.readBytes() }
        .decodeToString(),
    )
    bytes[13] = (bytes[13].toInt() xor 1).toByte()
    assertFailsWith<VaultError> { cipher.open("a", bytes) }
    assertFailsWith<VaultError> { cipher.open("a", ByteArray(MAX_OBJECT + 1)) }
    assertFailsWith<VaultError> { ByteArray(21).inputStream().limited(20) }
    assertEquals(256, (1..256).map { cipher.seal("a", text).take(12) }.toSet().size)
  }

  @Test
  fun noOverlapAndNoEcho() = paired { phone, desktop ->
    assertEquals("Science", desktop.value("SELECT name FROM feed"))
    assertEquals("Daily", desktop.value("SELECT name FROM feedGroup"))
    assertEquals("f", desktop.value("SELECT feedId FROM feedGroupFeed"))
    assertEquals("Science news", desktop.value("SELECT title FROM post"))
    assertEquals("0", desktop.value("SELECT count(*) FROM postContent"))
    assertTrue(
      box.files.all { (n, b) ->
        "Science" !in b.decodeToString() && "PRIVATE BODY" !in cipher.open(n, b)
      }
    )
    assertTrue(desktop.store.dirty().isEmpty())
    val before = box.gets to box.puts
    phone.protocol.sync()
    desktop.protocol.sync()
    assertEquals(before, box.gets to box.puts)
    phone.sql("UPDATE post SET flags=2")
    desktop.sql("UPDATE post SET flags=5,audioProgress=123")
    phone.protocol.sync()
    desktop.protocol.sync()
    phone.protocol.sync()
    assertEquals("3", phone.flag())
    assertEquals("7", desktop.flag())
    assertEquals("123", phone.value("SELECT audioProgress FROM post"))
    phone.sql("UPDATE post SET flags=0")
    phone.protocol.sync()
    desktop.protocol.sync()
    assertEquals("4", desktop.flag())
  }

  @Test
  fun deleteReAddAndRetainedBookmarks() = paired { a, b ->
    a.sql("UPDATE post SET flags=3")
    a.sql("UPDATE feed SET isDeleted=1")
    a.sql("DELETE FROM feedGroupFeed")
    a.sql("UPDATE feedGroup SET isDeleted=1")
    b.sql("UPDATE feed SET name='Renamed'")
    b.protocol.sync()
    a.protocol.sync()
    b.protocol.sync()
    assertEquals("1", b.value("SELECT isDeleted FROM feed"))
    assertEquals("1", b.value("SELECT isDeleted FROM feedGroup"))
    assertEquals("0", b.value("SELECT count(*) FROM feedGroupFeed"))
    assertEquals("3", b.flag())
    a.sql("UPDATE feed SET isDeleted=0")
    a.sql("UPDATE feedGroup SET isDeleted=0")
    a.sql("INSERT OR REPLACE INTO feedGroupFeed(feedGroupId,feedId) VALUES('g','f')")
    a.protocol.sync()
    b.protocol.sync()
    assertEquals("0", b.value("SELECT isDeleted FROM feed"))
    assertEquals("f", b.value("SELECT feedId FROM feedGroupFeed"))
    b.sql("DELETE FROM post")
    b.post()
    assertEquals("3", b.flag())
  }

  @Test
  fun interruptedWriteAndFrozenGeneration() = paired { a, b ->
    a.sql("UPDATE post SET flags=2")
    box.onPut = { throw IOException("Lost response") }
    assertFailsWith<IOException> { a.protocol.sync() }
    assertTrue(a.store.dirty().isNotEmpty())
    box.onPut = {}
    val count = box.puts
    a.protocol.sync()
    assertEquals(count, box.puts)
    a.sql("UPDATE post SET flags=3")
    box.onPut = { a.sql("UPDATE post SET flags=1") }
    a.protocol.sync()
    assertEquals(listOf(0L), a.store.dirty())
    b.protocol.sync()
    assertEquals("3", b.flag())
    box.onPut = {}
    a.protocol.sync()
    b.protocol.sync()
    assertEquals("1", b.flag())
    a.protocol.sync()
    assertEquals(2, box.files.keys.mapNotNull(Snapshot::parse).count { it.part == 0L })
  }

  @Test
  fun tamperingDoesNotAcknowledgeOrOverwrite() = paired { a, b ->
    a.sql("UPDATE post SET flags=2")
    a.protocol.sync()
    val key = box.files.keys.last()
    val saved = box.get(key)
    box.files[key]!![2] = (saved[2].toInt() xor 1).toByte()
    assertFailsWith<VaultError> { b.protocol.sync() }
    assertEquals("0", b.flag())
    box.files[key] = saved
    b.protocol.sync()
    assertEquals("2", b.flag())
    box.files.remove(key)
    b.protocol.sync()
    assertEquals("2", b.flag())
  }

  @Test
  fun changeCaptureAfterEnrollmentAndRollback() {
    Device().use { a ->
      a.link(true)
      a.seed()
      a.sql("UPDATE post SET flags=2")
      a.protocol.sync()
      assertFails {
        a.sql(
          "INSERT INTO user(id,name,email,avatarUrl,token,refreshToken) VALUES('id','name','email',NULL,'a','b')"
        )
      }
      Device().use { b ->
        b.link(false)
        assertEquals("2", b.flag())
        assertFails {
          b.store.transaction {
            b.sql("UPDATE post SET flags=1")
            error("cancel")
          }
        }
        assertTrue(b.store.dirty().isEmpty())
        assertEquals("2", b.flag())
        assertNotEquals(a.store.origin, b.store.origin)
        b.store.detach()
        b.sql("UPDATE post SET flags=0")
        assertFalse(b.store.active())
      }
    }
  }

  @Test
  fun keyringRecoveryAndThrottling() = runBlocking {
    Device().use { a ->
      val storage =
        object : SecureStorage {
          var secret: String? = null
          var locked = true

          override suspend fun put(key: String, value: String) {
            check(!locked)
            secret = value
          }

          override suspend fun get(key: String): String? {
            check(!locked)
            return secret
          }

          override suspend fun delete(key: String) {
            check(!locked)
            secret = null
          }
        }
      fun manager() = VaultManager(a.db, storage) { _, _, _, _ -> box }
      val first = manager()
      a.seed()
      first.connect("url", "me", "password", code, true)
      assertFalse(first.state.value.active)
      assertTrue(box.files.isEmpty())
      storage.locked = false
      first.connect("url", "me", "password", code, true)
      assertTrue(first.state.value.active)
      val restarted = manager()
      assertTrue(restarted.refresh())
      val before = box.lists
      assertTrue(restarted.sync(false))
      assertEquals(before, box.lists)
      a.sql("UPDATE post SET flags=3")
      box.error = VaultError("Access denied", Long.MAX_VALUE)
      assertFalse(restarted.sync(true))
      assertEquals(Long.MAX_VALUE, a.store.retry)
      box.error = null
      assertFalse(restarted.sync(false))
      val saved = storage.secret
      restarted.connect("url", "me", "new", code.take(37) + VaultCipher.generate().drop(37), false)
      assertEquals(saved, storage.secret)
      restarted.connect("url", "me", "new", code, false)
      assertTrue(a.store.dirty().isEmpty())
      storage.locked = true
      assertFalse(restarted.prepareForLocalReset())
      assertTrue(restarted.isActive())
      storage.locked = false
      assertTrue(restarted.prepareForLocalReset())
      assertEquals(null, storage.secret)
      assertFalse(a.store.active())
    }
  }

  @Test
  fun receivedHeadlinesRespectLocalTitleFilters() {
    Device().use { writer ->
      writer.seed()
      writer.link(true)
    }
    Device().use { reader ->
      reader.sql(
        """CREATE TABLE blockedWord(
        id TEXT PRIMARY KEY, content TEXT, isDeleted INTEGER DEFAULT 0, updatedAt INTEGER DEFAULT 0,
        targets TEXT, matchWholeWord INTEGER DEFAULT 0, isGlobal INTEGER DEFAULT 1,
        feedIds TEXT DEFAULT '', groupIds TEXT DEFAULT '')"""
      )
      reader.sql(
        "INSERT INTO blockedWord(id,content,targets) VALUES('00000000-0000-0000-0000-000000000001','Science','Title')"
      )
      val postAdapter =
        Post.Adapter(
          DateAdapter,
          DateAdapter,
          DateAdapter,
          DateAdapter,
          PostFlagsAdapter,
          DateAdapter,
        )
      val evaluator =
        BlockedWordsEvaluator(
          BlockedWordsQueries(reader.db, BlockedWord.Adapter(DateAdapter)),
          PostQueries(reader.db, postAdapter),
          PostSearchFTSQueries(reader.db, postAdapter),
          FeedGroupFeedQueries(reader.db),
        )
      reader.link(false, VaultStore(reader.db, evaluator))
      assertEquals("4", reader.flag())
    }
  }

  @Test
  fun webDavOverTls() {
    val cert = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
    val serverKeys = HandshakeCertificates.Builder().heldCertificate(cert).build()
    val trust = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
    val client =
      OkHttpClient.Builder()
        .sslSocketFactory(trust.sslSocketFactory(), trust.trustManager)
        .followRedirects(false)
        .build()
    MockWebServer().use { server ->
      server.useHttps(serverKeys.sslSocketFactory(), false)
      server.start()
      val url = server.url("/private/").toString()
      val dav = WebDav(url, "me", "password", cipher.id, client)
      assertFailsWith<VaultError> { WebDav("http://localhost/", "me", "password", cipher.id) }
      assertFailsWith<VaultError> {
        WebDav("https://me:password@localhost/", "me", "password", cipher.id)
      }
      server.enqueue(MockResponse().setResponseCode(201))
      dav.create()
      val mk = server.takeRequest()
      assertEquals("MKCOL", mk.method)
      assertEquals("/private/twine-${cipher.id}/", mk.path)
      server.enqueue(
        MockResponse()
          .setResponseCode(207)
          .setBody(
            """<d:multistatus xmlns:d="DAV:"><d:response><d:href>/vault/header.bin</d:href></d:response></d:multistatus>"""
          )
      )
      assertEquals(listOf("header.bin"), dav.list())
      assertEquals("1", server.takeRequest().getHeader("Depth"))
      server.enqueue(MockResponse().setResponseCode(201))
      dav.put("file.bin", byteArrayOf(1, 2))
      assertEquals("*", server.takeRequest().getHeader("If-None-Match"))
      server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", url))
      assertFailsWith<VaultError> { dav.get("file.bin") }
      server.enqueue(MockResponse().setResponseCode(401))
      assertEquals(Long.MAX_VALUE, assertFailsWith<VaultError> { dav.list() }.cooldown)
      server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "600"))
      assertEquals(600_000L, assertFailsWith<VaultError> { dav.list() }.cooldown)
      server.enqueue(MockResponse().setResponseCode(207).setBody("<!DOCTYPE xml><xml/>"))
      assertFails { dav.list() }
      Unit
    }
  }

  @Test
  fun koofrPublishesCiphertextWithoutOverwritingExistingFiles() {
    val cert = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
    val serverKeys = HandshakeCertificates.Builder().heldCertificate(cert).build()
    val trust = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
    MockWebServer().use { server ->
      server.useHttps(serverKeys.sslSocketFactory(), false)
      server.start()
      val client =
        OkHttpClient.Builder()
          .sslSocketFactory(trust.sslSocketFactory(), trust.trustManager)
          .addInterceptor { chain ->
            val request = chain.request()
            val local = request.url.newBuilder().host("localhost").port(server.port).build()
            chain.proceed(request.newBuilder().url(local).build())
          }
          .build()
      val dav = WebDav("https://app.koofr.net/dav/Koofr/News/", "me", "password", cipher.id, client)
      val bytes = cipher.seal("header.bin", "twine encrypted sync v1")
      server.enqueue(MockResponse().setResponseCode(201))
      server.enqueue(MockResponse().setResponseCode(412))
      server.enqueue(MockResponse().setResponseCode(204))
      assertFailsWith<VaultError> { dav.put("header.bin", bytes) }
      val staged = server.takeRequest()
      assertEquals("PUT", staged.method)
      assertTrue(staged.path.orEmpty().endsWith(".txt"))
      assertTrue(staged.body.readByteArray().contentEquals(bytes))
      val publish = server.takeRequest()
      assertEquals("MOVE", publish.method)
      assertEquals(staged.path, publish.path)
      assertEquals("F", publish.getHeader("Overwrite"))
      assertEquals(
        "https://app.koofr.net/dav/Koofr/News/twine-${cipher.id}/header.txt",
        publish.getHeader("Destination"),
      )
      val cleanup = server.takeRequest()
      assertEquals("DELETE", cleanup.method)
      assertEquals(staged.path, cleanup.path)

      server.enqueue(MockResponse().setResponseCode(404))
      server.enqueue(MockResponse().setBody(okio.Buffer().write(bytes)))
      assertTrue(dav.get("header.bin").contentEquals(bytes))
      assertTrue(server.takeRequest().path.orEmpty().endsWith("/header.txt"))
      assertTrue(server.takeRequest().path.orEmpty().endsWith("/header.bin"))

      server.enqueue(
        MockResponse()
          .setResponseCode(207)
          .setBody(
            """<d:multistatus xmlns:d="DAV:">
              <d:response><d:href>/vault/header.txt</d:href></d:response>
              <d:response><d:href>${staged.path}</d:href></d:response>
            </d:multistatus>"""
          )
      )
      assertEquals(listOf("header.bin"), dav.list())
    }
  }

  @Test
  fun truncatedObjectCanBeRetriedWithoutOverwritingIt() = paired { a, b ->
    a.sql("UPDATE post SET flags=3")
    box.onPut = { name -> box.files[name] = box.get(name).copyOf(10) }
    assertFailsWith<VaultError> { a.protocol.sync() }
    val damaged = box.files.keys.last()
    assertEquals(listOf(0L), a.store.dirty())
    assertFailsWith<VaultError> { b.protocol.sync() }
    assertEquals("0", b.flag())
    box.onPut = {}
    a.protocol.sync()
    assertEquals(10, box.get(damaged).size)
    b.protocol.sync()
    assertEquals("3", b.flag())
  }

  @Test
  fun equalClockWritersConverge() = paired { a, b ->
    a.sql("UPDATE feed SET name='A'")
    b.sql("UPDATE feed SET name='B'")
    a.protocol.sync()
    b.protocol.sync()
    a.protocol.sync()
    val winner = if (a.store.origin > b.store.origin) "A" else "B"
    assertEquals(winner, b.value("SELECT name FROM feed"))
    assertEquals(winner, a.value("SELECT name FROM feed"))
    val pass = box.puts
    a.protocol.sync()
    b.protocol.sync()
    assertEquals(pass, box.puts)
  }

  @Test
  fun olderBookmarkSurvivesExpiryAndLateEnrollment() {
    Device().use { a ->
      a.seed()
      a.sql("UPDATE post SET postDate=1,flags=3")
      a.link(true)
      assertTrue(box.files.keys.mapNotNull(Snapshot::parse).all { it.part == 0L })
      val expired = firstDay() - 1
      val foreign = "v1-${randomId()}-$expired-1-${randomId()}.bin"
      val mine = "v1-${a.store.origin}-$expired-1-${randomId()}.bin"
      box.files[foreign] = byteArrayOf(1)
      box.files[mine] = byteArrayOf(2)
      a.protocol.sync()
      assertTrue(foreign in box.files)
      assertFalse(mine in box.files)
      Device().use { b ->
        b.link(false)
        assertEquals("3", b.flag())
        assertEquals("Science news", b.value("SELECT title FROM post"))
      }
    }
  }

  @Test
  fun sameDayOnlyPublishesChangedPartition() = paired { a, b ->
    val before = box.puts
    a.sql(
      "INSERT INTO post(id,sourceId,title,description,postDate,createdAt,updatedAt,syncedAt,link) VALUES('b','f','New post','',${System.currentTimeMillis()},1,1,1,'https://example.org/new')"
    )
    assertTrue(a.store.dirty().single() > 0)
    a.protocol.sync()
    b.protocol.sync()
    assertEquals(before + 1, box.puts)
    assertEquals("New post", b.value("SELECT title FROM post WHERE id='b'"))
    assertTrue(b.store.dirty().isEmpty())
  }

  @Test
  fun roundTripThroughHttpsWebDav() {
    val cert = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
    val serverKeys = HandshakeCertificates.Builder().heldCertificate(cert).build()
    val trust = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
    val client =
      OkHttpClient.Builder()
        .sslSocketFactory(trust.sslSocketFactory(), trust.trustManager)
        .followRedirects(false)
        .build()
    MockWebServer().use { server ->
      server.useHttps(serverKeys.sslSocketFactory(), false)
      server.dispatcher =
        object : okhttp3.mockwebserver.Dispatcher() {
          override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse {
            val res = MockResponse()
            val base = "/dav/twine-${cipher.id}/"
            val path = request.path.orEmpty()
            if (!path.startsWith(base) || request.getHeader("Authorization") == null)
              return res.setResponseCode(401)
            val name = path.removePrefix(base)
            return when (request.method) {
              "MKCOL" -> res.setResponseCode(201)
              "PUT" -> {
                box.put(name, request.body.readByteArray())
                res.setResponseCode(201)
              }
              "GET" -> res.setBody(okio.Buffer().write(box.get(name)))
              "DELETE" -> {
                box.remove(name)
                res.setResponseCode(204)
              }
              "PROPFIND" -> {
                val body =
                  box.files.keys.joinToString("") {
                    "<d:response><d:href>$base$it</d:href></d:response>"
                  }
                res
                  .setResponseCode(207)
                  .setBody("""<d:multistatus xmlns:d="DAV:">$body</d:multistatus>""")
              }
              else -> res.setResponseCode(405)
            }
          }
        }
      server.start()
      fun dav() = WebDav(server.url("/dav/").toString(), "reader", "secret", cipher.id, client)
      Device().use { a ->
        a.seed()
        val writer = VaultProtocol(a.store, cipher, dav())
        writer.verify(true)
        a.store.attach(cipher.id, false)
        a.sql("UPDATE post SET flags=2")
        writer.sync()
      }
      Device().use { b ->
        val reader = VaultProtocol(b.store, VaultCipher(code), dav())
        reader.verify(false)
        b.store.attach(cipher.id, true)
        reader.sync()
        assertEquals("2", b.flag())
        assertEquals("Daily", b.value("SELECT name FROM feedGroup"))
        val before = server.requestCount
        reader.sync()
        assertEquals(before + 1, server.requestCount)
      }
    }
  }
}
