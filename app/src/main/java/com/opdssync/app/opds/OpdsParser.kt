package com.opdssync.app.opds

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.net.URI

object OpdsParser {

    fun parse(inputStream: InputStream, baseUrl: String): OpdsFeed {
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(inputStream, null)
        }

        var feedTitle = "Catalog"
        var nextUrl: String? = null
        var prevUrl: String? = null
        var searchUrl: String? = null
        val entries = mutableListOf<OpdsEntry>()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "title" -> {
                        if (parser.depth == 2) {
                            feedTitle = readText(parser)
                        }
                    }
                    "link" -> {
                        if (parser.depth == 2) {
                            val rel = parser.getAttributeValue(null, "rel") ?: ""
                            val href = parser.getAttributeValue(null, "href")
                            if (href != null) {
                                val resolved = resolveUrl(baseUrl, href)
                                when (rel) {
                                    "next" -> nextUrl = resolved
                                    "previous", "prev" -> prevUrl = resolved
                                    "search" -> {
                                        if (resolved.contains("{searchTerms}")) {
                                            searchUrl = resolved
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "entry" -> {
                        entries.add(parseEntry(parser, baseUrl))
                    }
                }
            }
            eventType = parser.next()
        }

        return OpdsFeed(
            title = feedTitle.ifBlank { "Catalog" },
            entries = entries,
            nextUrl = nextUrl,
            prevUrl = prevUrl,
            searchUrl = searchUrl
        )
    }

    private fun parseEntry(parser: XmlPullParser, baseUrl: String): OpdsEntry {
        var id = ""
        var title = "Untitled"
        var author: String? = null
        var summary: String? = null
        var navigationUrl: String? = null
        val acquisitions = mutableListOf<AcquisitionLink>()

        val entryDepth = parser.depth
        var eventType = parser.next()
        while (!(eventType == XmlPullParser.END_TAG && parser.depth == entryDepth)) {
            if (eventType == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "id" -> id = readText(parser)
                    "title" -> title = readText(parser)
                    "summary", "content" -> {
                        val text = readText(parser)
                        if (summary.isNullOrBlank() && text.isNotBlank()) {
                            summary = text
                        }
                    }
                    "author" -> author = parseAuthor(parser)
                    "link" -> {
                        val rel = parser.getAttributeValue(null, "rel") ?: ""
                        val type = parser.getAttributeValue(null, "type") ?: ""
                        val href = parser.getAttributeValue(null, "href")
                        if (href != null) {
                            val resolved = resolveUrl(baseUrl, href)
                            if (rel.startsWith("http://opds-spec.org/acquisition")) {
                                acquisitions.add(
                                    AcquisitionLink(
                                        url = resolved,
                                        type = type,
                                        formatLabel = formatFromMime(type, href)
                                    )
                                )
                            } else if (
                                navigationUrl == null &&
                                (rel == "subsection" || type.contains("atom+xml"))
                            ) {
                                navigationUrl = resolved
                            }
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        return OpdsEntry(
            id = id.ifBlank { title },
            title = title,
            author = author,
            summary = summary,
            navigationUrl = navigationUrl,
            acquisitionLinks = acquisitions
        )
    }

    private fun parseAuthor(parser: XmlPullParser): String? {
        val authorDepth = parser.depth
        var name: String? = null
        var eventType = parser.next()
        while (!(eventType == XmlPullParser.END_TAG && parser.depth == authorDepth)) {
            if (eventType == XmlPullParser.START_TAG && parser.name == "name") {
                name = readText(parser)
            }
            eventType = parser.next()
        }
        return name?.takeIf { it.isNotBlank() }
    }

    private fun readText(parser: XmlPullParser): String {
        val sb = StringBuilder()
        var eventType = parser.next()
        while (eventType == XmlPullParser.TEXT || eventType == XmlPullParser.CDSECT) {
            sb.append(parser.text ?: "")
            eventType = parser.next()
        }
        return sb.toString().trim()
    }

    private fun resolveUrl(baseUrl: String, href: String): String {
        return try {
            URI(baseUrl).resolve(href).toString()
        } catch (_: Exception) {
            href
        }
    }

    private fun formatFromMime(mime: String, href: String): String {
        return when {
            mime.contains("epub") || href.endsWith(".epub", ignoreCase = true) -> "EPUB"
            mime.contains("pdf") || href.endsWith(".pdf", ignoreCase = true) -> "PDF"
            mime.contains("mobi") || href.endsWith(".mobi", ignoreCase = true) -> "MOBI"
            mime.contains("cbz") || href.endsWith(".cbz", ignoreCase = true) -> "CBZ"
            mime.contains("cbr") || href.endsWith(".cbr", ignoreCase = true) -> "CBR"
            mime.contains("azw3") || href.endsWith(".azw3", ignoreCase = true) -> "AZW3"
            else -> mime.substringAfterLast('/').uppercase().ifBlank { "FILE" }
        }
    }
}
