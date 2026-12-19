package com.ounben.amaradio.logo

import android.util.Log
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Last source for a logo: the icon a station's own website declares. Many directory entries have
 * no logo or a dead link although their website has a good one.
 */
object SiteIcon {
    private const val TAG = "SiteIcon"
    private const val MAX_PAGE_CHARS = 400_000
    private const val TIMEOUT_MS = 6000

    /** Answers per homepage, "" for none, so a page is read once per app run. */
    private val cache = ConcurrentHashMap<String, String>()

    private val LINK = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val ATTRIBUTE = Regex("([a-zA-Z-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')")
    private val SIZE = Regex("(\\d+)x\\d+")

    /** The largest icon declared in [html], resolved against [pageUrl]. */
    fun parse(html: String, pageUrl: String): String? {
        return LINK.findAll(html).mapNotNull { link ->
            val attributes = ATTRIBUTE.findAll(link.value).associate {
                it.groupValues[1].lowercase() to it.groupValues[2].ifEmpty { it.groupValues[3] }
            }
            val rel = attributes["rel"]?.lowercase() ?: return@mapNotNull null
            val href = attributes["href"]?.replace("&amp;", "&")?.trim()
            // "mask-icon" is a single-colour silhouette, not a logo.
            if (href.isNullOrEmpty() || "icon" !in rel || "mask" in rel) return@mapNotNull null
            val url = try {
                URI(pageUrl).resolve(href.replace(" ", "%20")).toString()
            } catch (_: Exception) {
                return@mapNotNull null
            }
            if (!url.startsWith("http")) return@mapNotNull null
            val size = SIZE.find(attributes["sizes"].orEmpty())?.groupValues?.get(1)?.toIntOrNull()
                ?: if ("apple-touch" in rel) 180 else 16
            url to size
        }.maxByOrNull { it.second }?.first
    }

    /** Follows redirects itself: Java does not follow those from http to https. */
    private fun open(page: String): HttpURLConnection {
        var address = URL(page)
        var hops = 0
        while (true) {
            val connection = address.openConnection() as HttpURLConnection
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", "Mozilla/5.0")
            val next = connection.getHeaderField("Location")
            if (next == null || connection.responseCode !in 300..399 || ++hops > 5) return connection
            connection.disconnect()
            address = URL(address, next)
        }
    }

    /** Blocking: do not call on the main thread. */
    fun find(homepage: String?): String? {
        val page = homepage?.trim().orEmpty()
        if (!page.startsWith("http://") && !page.startsWith("https://")) return null
        return cache.getOrPut(page) {
            try {
                val connection = open(page)
                try {
                    val html = connection.inputStream.bufferedReader().use { reader ->
                        val buffer = CharArray(MAX_PAGE_CHARS)
                        var length = 0
                        while (length < buffer.size) {
                            val read = reader.read(buffer, length, buffer.size - length)
                            if (read < 0) break
                            length += read
                        }
                        String(buffer, 0, length)
                    }
                    parse(html, connection.url.toString()).orEmpty()
                } finally {
                    connection.disconnect()
                }
            } catch (t: Throwable) {
                Log.w(TAG, "No icon from $page", t)
                ""
            }
        }.ifEmpty { null }
    }
}
