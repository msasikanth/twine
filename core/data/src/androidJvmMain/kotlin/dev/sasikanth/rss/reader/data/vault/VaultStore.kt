// SPDX-License-Identifier: GPL-3.0
package dev.sasikanth.rss.reader.data.vault

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import dev.sasikanth.rss.reader.data.repository.BlockedWordsEvaluator
import kotlinx.serialization.json.Json

internal typealias Rows = List<List<String>>

internal const val DAY = 86400000L

internal fun firstDay() = System.currentTimeMillis() / DAY - 29

internal class VaultStore(
  private val db: SqlDriver,
  private val blockedWords: BlockedWordsEvaluator? = null,
) : TransacterImpl(db) {
  private fun SqlPreparedStatement.params(values: Array<out String>) {
    values.forEachIndexed { index, value -> bindString(index, value) }
  }

  private fun exec(sql: String, vararg values: String) =
    db.execute(null, sql, values.size) { params(values) }.value

  private fun rows(n: Int, sql: String, vararg values: String): Rows =
    db
      .executeQuery(
        null,
        sql,
        { cursor ->
          QueryResult.Value(
            buildList { while (cursor.next().value) add(List(n) { cursor.getString(it)!! }) }
          )
        },
        values.size,
      ) {
        params(values)
      }
      .value

  private fun scalar(sql: String, vararg values: String) =
    rows(1, sql, *values).firstOrNull()?.first()

  fun active() =
    scalar("SELECT 1 FROM sqlite_master WHERE type='table' AND name='twv_config'") != null

  fun checkLocal() {
    if (scalar("SELECT 1 FROM user LIMIT 1") != null)
      throw VaultError("Sign out of other sync services first.")
  }

  val origin
    get() = scalar("SELECT origin FROM twv_config")!!

  val vaultId
    get() = scalar("SELECT vault FROM twv_config")!!

  val last
    get() = scalar("SELECT last FROM twv_config")!!.toLong()

  val retry
    get() = scalar("SELECT retry FROM twv_config")!!.toLong()

  fun pause(until: Long) = exec("UPDATE twv_config SET retry=?", until.toString())

  fun success(now: Long) = exec("UPDATE twv_config SET last=?,retry=0", now.toString())

  // Triggers and their originating Twine writes share a SQLite transaction, including bulk edits.
  fun attach(id: String, joining: Boolean) = transaction {
    checkLocal()
    exec(
      "CREATE TABLE twv_config(origin TEXT PRIMARY KEY, vault TEXT NOT NULL, clock INTEGER, applying INTEGER DEFAULT 0, last INTEGER DEFAULT 0, retry INTEGER DEFAULT 0)"
    )
    exec(
      "INSERT INTO twv_config(origin,vault,clock) VALUES(?,?,?)",
      randomId(),
      id,
      if (joining) "1" else "2",
    )
    exec(
      "CREATE TABLE twv_cell(origin TEXT,part INTEGER,kind TEXT,a TEXT,b TEXT,value TEXT,stamp INTEGER, PRIMARY KEY(origin,part,kind,a,b))"
    )
    exec("CREATE INDEX twv_lookup ON twv_cell(kind,a,b,stamp DESC,origin DESC)")
    exec("CREATE TABLE twv_pending(part INTEGER PRIMARY KEY, generation INTEGER NOT NULL)")
    exec(
      "CREATE TABLE twv_seen(origin TEXT,part INTEGER,generation INTEGER, PRIMARY KEY(origin,part))"
    )
    exec(
      "CREATE TRIGGER twv_guard BEFORE INSERT ON user BEGIN SELECT RAISE(ABORT,'Disconnect encrypted sync first'); END"
    )
    definitions(
      "feed",
      "f",
      "d",
      "name,icon,description,link,homepageLink,CAST(createdAt AS TEXT)",
      "name,link",
    )
    definitions("feedGroup", "g", "x", "name,CAST(createdAt AS TEXT)", "name")
    seed("feedGroupFeed", "m", "feedGroupId", "feedId", "'1'")
    capture("feedGroupFeed", "INSERT", "m", "new.feedGroupId", "new.feedId", "'1'")
    capture("feedGroupFeed", "DELETE", "m", "old.feedGroupId", "old.feedId", "'0'")
    val stub =
      "json_array(title,substr(description,1,400),link,CAST(postDate AS TEXT),CAST(createdAt AS TEXT))"
    val fresh = "postDate >= (CAST(strftime('%s','now') AS INTEGER)-2592000)*1000"
    seed("post", "h", "id", "sourceId", stub, fresh, today)
    capture(
      "post",
      "INSERT",
      "h",
      "new.id",
      "new.sourceId",
      qualified(stub),
      qualified(fresh),
      today,
    )
    val book = "CASE WHEN flags&1 THEN $stub ELSE '' END"
    seed("post", "b", "id", "sourceId", book, "(flags&1)!=0")
    seed("post", "r", "id", "sourceId", "'1'", "(flags&2)!=0")
    seed("post", "p", "id", "sourceId", "audioProgress", "audioProgress>0")
    capture(
      "post",
      "UPDATE",
      "b",
      "new.id",
      "new.sourceId",
      qualified(book),
      "(old.flags&1)!=(new.flags&1)",
    )
    capture(
      "post",
      "UPDATE",
      "r",
      "new.id",
      "new.sourceId",
      "(new.flags&2)/2",
      "(old.flags&2)!=(new.flags&2)",
    )
    capture(
      "post",
      "UPDATE",
      "p",
      "new.id",
      "new.sourceId",
      "new.audioProgress",
      "old.audioProgress!=new.audioProgress",
    )
    exec("INSERT INTO twv_pending SELECT part,MAX(stamp) FROM twv_cell GROUP BY part")
    // A feed refresh may restore a locally pruned post. Insert defaults are not user edits.
    exec(
      """CREATE TRIGGER twv_restore AFTER INSERT ON post WHEN $local BEGIN
      UPDATE twv_config SET applying=1;
      UPDATE post SET ${flagAssignments()} WHERE id=new.id AND sourceId=new.sourceId;
      UPDATE twv_config SET applying=0;
    END"""
    )
  }

  private fun definitions(
    table: String,
    kind: String,
    del: String,
    fields: String,
    changes: String,
  ) {
    val value = "json_array($fields)"
    seed(table, kind, "id", "''", value)
    seed(table, del, "id", "''", "'1'", "isDeleted=1")
    capture(table, "INSERT", kind, "new.id", "''", qualified(value))
    capture(table, "INSERT", del, "new.id", "''", "new.isDeleted")
    capture(
      table,
      "UPDATE",
      kind,
      "new.id",
      "''",
      qualified(value),
      changes.split(",").joinToString(" OR ") { "old.$it IS NOT new.$it" },
    )
    capture(table, "UPDATE", del, "new.id", "''", "new.isDeleted", "old.isDeleted!=new.isDeleted")
    capture(table, "DELETE", del, "old.id", "''", "'1'")
  }

  private fun qualified(expr: String) =
    expr.replace(
      Regex("""\b(name|icon|description|link|homepageLink|createdAt|title|postDate|flags)\b""")
    ) {
      "new." + it.value
    }

  private val local = "(SELECT applying=0 FROM twv_config)"
  private val today = "CAST(strftime('%s','now') AS INTEGER)/86400"

  private fun seed(
    table: String,
    kind: String,
    a: String,
    b: String,
    value: String,
    condition: String = "1",
    part: String = "0",
  ) {
    exec(
      "INSERT INTO twv_cell SELECT origin,$part,'$kind',$a,$b,$value,clock FROM $table CROSS JOIN twv_config WHERE $condition"
    )
  }

  private fun capture(
    table: String,
    event: String,
    kind: String,
    a: String,
    b: String,
    value: String,
    condition: String = "1",
    part: String = "0",
  ) {
    exec(
      """CREATE TRIGGER twv_${kind}_$event AFTER $event ON $table WHEN $local AND ($condition) BEGIN
      UPDATE twv_config SET clock=clock+1;
      INSERT INTO twv_cell SELECT origin,$part,'$kind',$a,$b,$value,clock FROM twv_config WHERE 1
      ON CONFLICT(origin,part,kind,a,b) DO UPDATE SET value=excluded.value,stamp=excluded.stamp;
      INSERT INTO twv_pending SELECT $part,clock FROM twv_config WHERE 1
      ON CONFLICT(part) DO UPDATE SET generation=excluded.generation;
    END"""
    )
  }

  fun detach() = transaction {
    rows(1, "SELECT name FROM sqlite_master WHERE type='trigger' AND name GLOB 'twv_*'").forEach {
      val name = it.single()
      require(name.matches(Regex("twv_[a-zA-Z_]+")))
      exec("DROP TRIGGER $name")
    }
    for (table in listOf("pending", "seen", "cell", "config")) exec("DROP TABLE twv_$table")
  }

  fun expire() = transaction {
    for (table in listOf("cell", "seen", "pending")) exec(
      "DELETE FROM twv_$table WHERE part>0 AND part<?",
      firstDay().toString(),
    )
  }

  fun seen(owner: String, part: Long) =
    scalar("SELECT generation FROM twv_seen WHERE origin=? AND part=?", owner, part.toString())
      ?.toLong() ?: 0L

  private fun acknowledge(owner: String, part: Long, generation: Long) {
    exec(
      """INSERT INTO twv_seen VALUES(?,?,?) ON CONFLICT(origin,part) DO UPDATE
      SET generation=MAX(generation,excluded.generation)""",
      owner,
      part.toString(),
      generation.toString(),
    )
  }

  fun confirm(part: Long, generation: Long) = transaction {
    acknowledge(origin, part, generation)
    exec(
      "DELETE FROM twv_pending WHERE part=? AND generation=?",
      part.toString(),
      generation.toString(),
    )
  }

  fun dirty() = rows(1, "SELECT part FROM twv_pending ORDER BY part").map { it.single().toLong() }

  fun snapshot(part: Long) =
    rows(
      5,
      "SELECT kind,a,b,value,stamp FROM twv_cell WHERE origin=? AND part=? ORDER BY kind,a,b",
      origin,
      part.toString(),
    )

  fun merge(obj: Snapshot, cells: Rows) {
    transaction {
      if (seen(obj.owner, obj.part) >= obj.generation) return@transaction
      exec(
        "UPDATE twv_config SET applying=1,clock=MAX(clock,CAST(? AS INTEGER))",
        obj.generation.toString(),
      )
      for ((kind, a, b, value, stamp) in cells) {
        exec(
          """INSERT INTO twv_cell VALUES(?,?,?,?,?,?,?)
          ON CONFLICT(origin,part,kind,a,b) DO UPDATE SET value=excluded.value,stamp=excluded.stamp
          WHERE excluded.stamp>stamp""",
          obj.owner,
          obj.part.toString(),
          kind,
          a,
          b,
          value,
          stamp,
        )
      }
      materialize(obj)
      acknowledge(obj.owner, obj.part, obj.generation)
      exec("UPDATE twv_config SET applying=0")
    }
    db.notifyListeners("feed", "feedGroup", "feedGroupFeed", "post", "postContent")
  }

  private fun winner(kind: String) =
    """(SELECT value FROM twv_cell WHERE kind='$kind' AND a=post.id AND b=post.sourceId ORDER BY stamp DESC,origin DESC LIMIT 1)"""

  private fun flagAssignments() =
    """flags=(flags & ~3) |
    COALESCE(${winner("b")}!='',flags&1) |
    COALESCE(2*${winner("r")},flags&2),
    audioProgress=COALESCE(${winner("p")},audioProgress)"""

  private fun materialize(obj: Snapshot) {
    val imported = mutableSetOf<String>()
    // Replay only this day's headlines on a daily download. Durable changes can make
    // previously unseen feeds available, so they also reconcile retained headlines.
    if (obj.part != 0L) {
      val articles =
        rows(
          3,
          "SELECT a,b,value FROM twv_cell WHERE origin=? AND part=?",
          obj.owner,
          obj.part.toString(),
        )
      for ((a, b, value) in articles) {
        if (insertHeadline("h", a, b, value)) imported.add(a)
      }
      exec(
        """UPDATE post SET ${flagAssignments()} WHERE (id,sourceId) IN
        (SELECT a,b FROM twv_cell WHERE origin=? AND part=?)""",
        obj.owner,
        obj.part.toString(),
      )
      if (imported.isNotEmpty()) blockedWords?.reconcilePostIds(imported)
      return
    }
    val winners =
      """SELECT kind,a,b,value FROM (SELECT *,ROW_NUMBER() OVER
      (PARTITION BY kind,a,b ORDER BY stamp DESC,origin DESC) AS priority FROM twv_cell
      WHERE kind IN ('f','g','x','d','m','h','b')) WHERE priority=1
      ORDER BY CASE kind WHEN 'f' THEN 1 WHEN 'g' THEN 2 WHEN 'd' THEN 3 WHEN 'x' THEN 4 WHEN 'm' THEN 5 ELSE 6 END"""
    for ((kind, a, b, value) in rows(4, winners)) {
      when (kind) {
        "f" -> {
          val args = Json.decodeFromString<List<String>>(value)
          exec(
            """INSERT INTO feed(id,name,icon,description,link,homepageLink,createdAt) VALUES(?,?,?,?,?,?,?)
            ON CONFLICT(id) DO UPDATE SET name=excluded.name,link=excluded.link WHERE feed.name!=excluded.name OR feed.link!=excluded.link""",
            a,
            *args.toTypedArray(),
          )
        }
        "g" -> {
          val (name, date) = Json.decodeFromString<List<String>>(value)
          exec(
            "INSERT INTO feedGroup(id,name,createdAt,updatedAt) VALUES(?,?,?,?) ON CONFLICT(id) DO UPDATE SET name=excluded.name WHERE feedGroup.name!=excluded.name",
            a,
            name,
            date,
            date,
          )
        }
        "x",
        "d" -> {
          val table = if (kind == "d") "feed" else "feedGroup"
          exec("UPDATE $table SET isDeleted=? WHERE id=? AND isDeleted!=?", value, a, value)
          if (kind == "d" && value == "1")
            exec("DELETE FROM post WHERE sourceId=? AND (flags&1)=0", a)
        }
        "m" ->
          if (value == "1") {
            exec(
              "INSERT OR IGNORE INTO feedGroupFeed(feedGroupId,feedId) SELECT ?,? WHERE EXISTS(SELECT 1 FROM feedGroup WHERE id=?) AND EXISTS(SELECT 1 FROM feed WHERE id=?)",
              a,
              b,
              a,
              b,
            )
          } else exec("DELETE FROM feedGroupFeed WHERE feedGroupId=? AND feedId=?", a, b)
        "b",
        "h" ->
          if (value.isNotEmpty() && insertHeadline(kind, a, b, value)) {
            imported.add(a)
          }
      }
    }
    exec(
      """UPDATE post SET ${flagAssignments()} WHERE (id,sourceId) IN(
      SELECT a,b FROM twv_cell WHERE kind IN ('r','b','p'))"""
    )
    exec(
      "DELETE FROM post WHERE sourceId IN (SELECT id FROM feed WHERE isDeleted=1) AND (flags&1)=0"
    )
    if (imported.isNotEmpty()) blockedWords?.reconcilePostIds(imported)
  }

  private fun insertHeadline(kind: String, a: String, b: String, value: String): Boolean {
    val (title, description, link, date, created) = Json.decodeFromString<List<String>>(value)
    return exec(
      """INSERT OR IGNORE INTO post(id,sourceId,title,description,link,postDate,createdAt,updatedAt,syncedAt)
            SELECT ?,?,?,?,?,?,?,0,0 WHERE EXISTS(SELECT 1 FROM feed WHERE id=? AND (isDeleted=0 OR ?='b'))""",
      a,
      b,
      title,
      description,
      link,
      date,
      created,
      b,
      kind,
    ) > 0
  }
}
