// SPDX-License-Identifier: GPL-3.0
package dev.sasikanth.rss.reader.data.vault

import kotlinx.serialization.json.Json

private const val HEADER = "header.bin"
private const val MARKER = "twine encrypted sync v1"
private val filename =
  Regex("""v1-([a-f0-9]{32})-(0|[1-9][0-9]{0,6})-([1-9][0-9]{0,17})-[0-9a-f]{32}\.bin""")

internal data class Snapshot(
  val owner: String,
  val part: Long,
  val generation: Long,
  val name: String,
) {
  companion object {
    fun parse(name: String): Snapshot? {
      val (origin, part, generation) = filename.matchEntire(name)?.destructured ?: return null
      return Snapshot(origin, part.toLong(), generation.toLong(), name)
    }
  }

  fun validate(cells: Rows) {
    require(cells.isNotEmpty() && cells.size <= 150000)
    val ids = hashSetOf<Triple<String, String, String>>()
    var highest = 0L
    for (row in cells) {
      require(row.size == 5)
      val (kind, a, b, value, s) = row
      require(ids.add(Triple(kind, a, b)) && a.length in 1..8192 && b.length <= 8192)
      require((kind == "h") == (part != 0L))
      require((kind in listOf("f", "g", "x", "d")) == b.isEmpty())
      val stamp = s.toLong()
      require(stamp in 1..generation)
      highest = maxOf(highest, stamp)
      when (kind) {
        "f",
        "g",
        "h",
        "b" -> {
          if (kind == "b" && value.isEmpty()) continue
          val fields = Json.decodeFromString<List<String>>(value)
          require(
            fields.size ==
              when (kind) {
                "f" -> 6
                "g" -> 2
                else -> 5
              }
          )
          require(fields.last().toLongOrNull() != null)
          if (kind == "h" || kind == "b") require(fields[3].toLongOrNull() != null)
          if (kind == "f")
            require(fields[3].startsWith("https://", true) || fields[3].startsWith("http://", true))
        }
        "x",
        "d",
        "r",
        "m" -> require(value == "0" || value == "1")
        "p" -> require(value.toLong() >= 0)
        else -> throw VaultError("Unsupported vault format.")
      }
    }
    require(highest == generation)
  }
}

internal class VaultProtocol(
  private val store: VaultStore,
  private val cipher: VaultCipher,
  private val mailbox: Mailbox,
) {
  fun verify(create: Boolean) {
    if (create) {
      mailbox.create()
      mailbox.put(HEADER, cipher.seal(HEADER, MARKER))
    }
    if (cipher.open(HEADER, mailbox.get(HEADER)) != MARKER)
      throw VaultError("Unknown vault version.")
  }

  // A dropped PUT may leave a partial object. A retry can publish a fresh immutable
  // copy of the same frozen generation. Never fall back to an older generation.
  private fun verified(copies: List<Snapshot>): Rows? {
    if (copies.size > 8) throw VaultError("Too many duplicate objects. Check vault storage.")
    for (obj in copies) {
      val bytes = mailbox.get(obj.name)
      val text =
        try {
          cipher.open(obj.name, bytes)
        } catch (e: VaultError) {
          continue
        }
      return Json.decodeFromString<Rows>(text).also(obj::validate)
    }
    return null
  }

  fun sync(checkRunning: () -> Unit = {}) {
    store.checkLocal()
    require(store.vaultId == cipher.id)
    val origin = store.origin
    val listed = mailbox.list().mapNotNull(Snapshot::parse)
    val groups =
      listed.filter { it.part == 0L || it.part >= firstDay() }.groupBy { it.owner to it.part }
    store.expire()
    // Never hold SQLite locks across a network request.
    for (items in groups.values.sortedBy { it.first().part }) {
      val newest = items.maxBy { it.generation }
      if (newest.owner == origin || newest.generation <= store.seen(newest.owner, newest.part))
        continue
      checkRunning()
      val rows =
        verified(items.filter { it.generation == newest.generation })
          ?: throw VaultError(
            "Remote data failed authentication. Your local copy is unchanged for this partition."
          )
      checkRunning()
      store.merge(newest, rows)
    }

    for (part in store.dirty()) {
      checkRunning()
      val frozen = store.snapshot(part)
      val generation = frozen.maxOf { it.last().toLong() }
      val mine = groups[origin to part].orEmpty()
      val existing = verified(mine.filter { it.generation == generation })
      if (existing == null) {
        val obj =
          Snapshot(origin, part, generation, "v1-$origin-$part-$generation-${randomId()}.bin")
        obj.validate(frozen)
        val body = cipher.seal(obj.name, Json.encodeToString(frozen))
        mailbox.put(obj.name, body)
        if (verified(listOf(obj)) != frozen)
          throw VaultError("Upload verification failed. Changes retained.")
      } else if (existing != frozen)
        throw VaultError("Conflicting device identity. Check for cloned devices.")
      checkRunning()
      store.confirm(part, generation)
    }
    for ((key, items) in groups) {
      if (key.first != origin) continue
      val confirmed = store.seen(origin, key.second)
      val old = items.filter { it.generation < confirmed }.sortedByDescending { it.generation }
      // Only remove older copies after a confirmed replacement is visible on the server.
      if (items.any { it.generation == confirmed })
        old.drop(1).forEach {
          checkRunning()
          mailbox.remove(it.name)
        }
    }
    listed
      .filter { it.owner == origin && it.part in 1 until firstDay() }
      .forEach {
        checkRunning()
        mailbox.remove(it.name)
      }
  }
}
