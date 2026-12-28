// SPDX-License-Identifier: GPL-3.0
package dev.sasikanth.rss.reader.data.vault

import java.io.StringReader
import java.net.URI
import java.util.concurrent.TimeUnit
import javax.xml.parsers.SAXParserFactory
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

internal interface Mailbox {
  fun create()

  fun list(): List<String>

  fun get(name: String): ByteArray

  fun put(name: String, bytes: ByteArray)

  fun remove(name: String)
}

private val http by lazy {
  OkHttpClient.Builder()
    .followRedirects(false)
    .followSslRedirects(false)
    .retryOnConnectionFailure(false)
    .callTimeout(40, TimeUnit.SECONDS)
    .build()
}

private val koofrStagingName = Regex("upload-[a-f0-9]{32}\\.txt")

internal class WebDav(
  base: String,
  user: String,
  password: String,
  id: String,
  private val client: OkHttpClient = http,
) : Mailbox {
  private val root =
    base
      .toHttpUrlOrNull()
      ?.takeIf {
        it.isHttps &&
          it.username.isEmpty() &&
          it.password.isEmpty() &&
          it.query == null &&
          it.fragment == null
      }
      ?.newBuilder()
      ?.addPathSegment("twine-$id")
      ?.addPathSegment("")
      ?.build()
      ?: throw VaultError(
        "Enter an HTTPS WebDAV folder URL without credentials, query or fragment."
      )
  private val koofr =
    root.host == "app.koofr.net" && root.port == 443 && root.encodedPath.startsWith("/dav/Koofr/")
  private val auth = Credentials.basic(user, password, Charsets.UTF_8)

  init {
    if (user.isBlank() || ':' in user || password.isBlank())
      throw VaultError("Enter a WebDAV username and app password.")
  }

  private fun objectName(name: String) = if (koofr) name.removeSuffix(".bin") + ".txt" else name

  private fun request(
    method: String,
    name: String = "",
    data: ByteArray? = null,
    destination: String? = null,
    fallbackName: String? = null,
  ): ByteArray {
    val builder =
      Request.Builder()
        .url(if (name.isEmpty()) root else root.newBuilder().addPathSegment(name).build())
        .header("Authorization", auth)
        .header("Cache-Control", "no-cache")
    val type = if (method == "PROPFIND") "application/xml" else "application/octet-stream"
    if (method == "PROPFIND") builder.header("Depth", "1")
    if (method == "PUT") builder.header("If-None-Match", "*")
    if (destination != null) {
      builder.header(
        "Destination",
        root.newBuilder().addPathSegment(destination).build().toString(),
      )
      builder.header("Overwrite", "F")
    }
    val request = builder.method(method, data?.toRequestBody(type.toMediaType())).build()
    return client.newCall(request).execute().use { r ->
      if (r.code == 404 && fallbackName != null) {
        r.close()
        return@use request(method, fallbackName)
      }
      val ok =
        when (method) {
          "PROPFIND" -> r.code == 207
          "GET" -> r.code == 200
          "MKCOL",
          "MOVE" -> r.code == 201
          "DELETE" -> r.code in listOf(200, 204, 404)
          else -> r.code in listOf(200, 201, 204)
        }
      if (!ok)
        throw when (r.code) {
          401,
          403 ->
            VaultError(
              "WebDAV access denied. Check credentials and permissions, then reconnect.",
              Long.MAX_VALUE,
            )
          429,
          503 ->
            VaultError(
              "WebDAV busy. Sync will retry later.",
              (r.header("Retry-After")?.toLongOrNull() ?: 1800L).coerceIn(300, 86400) * 1000,
            )
          404,
          409 -> VaultError("Folder or vault missing. Check the URL and recovery code.")
          in 300..399 -> VaultError("Redirect blocked. Use the final HTTPS folder URL.")
          else -> VaultError("WebDAV $method failed (HTTP ${r.code}).")
        }
      if (method == "GET" || method == "PROPFIND")
        requireNotNull(r.body)
          .byteStream()
          .limited(if (method == "GET") MAX_OBJECT else 2 * 1024 * 1024)
      else byteArrayOf()
    }
  }

  override fun create() {
    request("MKCOL")
  }

  override fun get(name: String): ByteArray {
    val remote = objectName(name)
    return request("GET", remote, fallbackName = name.takeIf { it != remote })
  }

  override fun put(name: String, bytes: ByteArray) {
    if (!koofr) {
      request("PUT", name, bytes)
      return
    }
    // Koofr may drop .bin download bodies and ignore conditional PUT. Publish via no-overwrite
    // MOVE.
    val stage = "upload-${randomId()}.txt"
    try {
      request("PUT", stage, bytes)
      request("MOVE", stage, destination = objectName(name))
    } catch (e: Exception) {
      try {
        request("DELETE", stage)
      } catch (cleanup: Exception) {
        e.addSuppressed(cleanup)
      }
      throw e
    }
  }

  override fun remove(name: String) {
    val remote = objectName(name)
    request("DELETE", remote, fallbackName = name.takeIf { it != remote })
  }

  override fun list(): List<String> {
    val xml =
      request(
          "PROPFIND",
          data =
            """<D:propfind xmlns:D="DAV:"><D:prop><D:resourcetype/></D:prop></D:propfind>"""
              .encodeToByteArray(),
        )
        .decodeToString(throwOnInvalidSequence = true)
    // Only UTF-8 character input reaches the parser. Never fetch server-supplied URLs.
    require(!xml.contains("<!DOCTYPE", true) && !xml.contains('\u0000'))
    val names = mutableSetOf<String>()
    val handler =
      object : DefaultHandler() {
        var href: StringBuilder? = null
        var depth = 0
        var response = false

        override fun resolveEntity(publicId: String?, systemId: String?): InputSource =
          error("External entity")

        override fun startElement(
          uri: String,
          localName: String,
          qName: String,
          attributes: Attributes,
        ) {
          depth++
          require(depth <= 32 && href == null)
          if (depth == 1) require(uri == "DAV:" && localName == "multistatus")
          if (depth == 2) response = uri == "DAV:" && localName == "response"
          if (depth == 3 && response && uri == "DAV:" && localName == "href") href = StringBuilder()
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
          href?.append(ch, start, length)
        }

        override fun endElement(uri: String, localName: String, qName: String) {
          href?.let {
            val path = URI(it.toString().trim()).rawPath.orEmpty()
            val file = path.substringAfterLast('/')
            if (
              file.matches(Regex("[a-z0-9.-]{1,160}")) && !(koofr && koofrStagingName.matches(file))
            ) {
              val canonical =
                if (koofr && file.endsWith(".txt")) file.dropLast(4) + ".bin" else file
              names.add(canonical)
            }
            require(names.size <= 4096)
            href = null
          }
          depth--
        }
      }
    SAXParserFactory.newInstance()
      .apply { isNamespaceAware = true }
      .newSAXParser()
      .parse(InputSource(StringReader(xml)), handler)
    if ("header.bin" !in names)
      throw VaultError("Incomplete vault listing. Check WebDAV permissions.")
    return names.toList()
  }
}
