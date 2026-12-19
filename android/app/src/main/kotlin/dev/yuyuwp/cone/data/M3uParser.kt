package dev.yuyuwp.cone.data

import java.net.URLDecoder
import java.util.UUID

object M3uParser {

    private val attrRegex = Regex("""([a-zA-Z0-9_-]+)\s*=\s*"([^"]*)"|([a-zA-Z0-9_-]+)\s*=\s*([^\s,]+)""")

    fun parse(content: String, playlistId: String = UUID.randomUUID().toString()): List<Channel> {
        val lines = content.lineSequence().map { it.trim() }.toList()
        val channels = mutableListOf<Channel>()

        var pendingName: String? = null
        var pendingGroup: String? = null
        var pendingLogo: String? = null
        var pendingCountry: String? = null
        var pendingReferer: String? = null
        var pendingUserAgent: String? = null

        var index = 0
        for (rawLine in lines) {
            if (rawLine.isEmpty()) continue
            val line = rawLine.removePrefix("\uFEFF")

            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val attrs = mutableMapOf<String, String>()
                    val commaIdx = findTitleComma(line)
                    val metaPart = if (commaIdx >= 0) line.substring(0, commaIdx) else line
                    val titlePart = if (commaIdx >= 0) line.substring(commaIdx + 1).trim() else ""

                    for (match in attrRegex.findAll(metaPart)) {
                        val key = (match.groupValues[1].ifEmpty { match.groupValues[3] }).lowercase()
                        val value = match.groupValues[2].ifEmpty { match.groupValues[4] }
                        attrs[key] = value
                    }

                    pendingName = titlePart.ifBlank { attrs["tvg-name"]?.ifBlank { null } }
                    pendingGroup = attrs["group-title"]?.ifBlank { null }?.split(";")?.firstOrNull()?.trim()
                    pendingLogo = attrs["tvg-logo"]?.ifBlank { null }
                    pendingCountry = attrs["tvg-country"]?.ifBlank { null }
                }

                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    val grp = line.substringAfter(":").trim()
                    if (grp.isNotEmpty() && pendingGroup.isNullOrBlank()) {
                        pendingGroup = grp
                    }
                }

                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = line.substringAfter(":").trim()
                    when {
                        opt.startsWith("http-referrer=", ignoreCase = true) ->
                            pendingReferer = opt.substringAfter("=").trim().ifBlank { null }
                        opt.startsWith("http-user-agent=", ignoreCase = true) ->
                            pendingUserAgent = opt.substringAfter("=").trim().ifBlank { null }
                    }
                }

                line.startsWith("#") -> Unit

                else -> {
                    val (cleanUrl, pipeReferer, pipeUa) = parseKodiHeaders(line)
                    if (cleanUrl.startsWith("http://", ignoreCase = true) ||
                        cleanUrl.startsWith("https://", ignoreCase = true) ||
                        cleanUrl.startsWith("rtsp://", ignoreCase = true) ||
                        cleanUrl.startsWith("rtmp://", ignoreCase = true)
                    ) {
                        index++
                        val fallbackName = cleanUrl.substringAfterLast('/')
                            .substringBefore('?')
                            .ifBlank { "Channel $index" }
                        val finalName = pendingName?.ifBlank { null } ?: fallbackName
                        val format = when {
                            cleanUrl.contains(".m3u8", ignoreCase = true) -> "hls"
                            cleanUrl.contains(".mpd", ignoreCase = true) -> "dash"
                            else -> "auto"
                        }

                        channels += Channel(
                            id = "${playlistId.take(8)}-$index-${finalName.hashCode().toUInt()}",
                            name = finalName,
                            url = cleanUrl,
                            group = pendingGroup?.ifBlank { null } ?: "Uncategorized",
                            logo = pendingLogo,
                            format = format,
                            country = pendingCountry,
                            referer = pendingReferer ?: pipeReferer,
                            userAgent = pendingUserAgent ?: pipeUa,
                        )
                    }

                    pendingName = null
                    pendingGroup = null
                    pendingLogo = null
                    pendingCountry = null
                    pendingReferer = null
                    pendingUserAgent = null
                }
            }
        }

        return channels
    }

    fun export(playlists: List<Playlist>): String {
        val sb = StringBuilder("#EXTM3U\n")
        for (playlist in playlists) {
            for (ch in playlist.channels) {
                val attrs = buildList {
                    if (!ch.logo.isNullOrBlank() && !ch.logo.startsWith("file:///android_asset")) {
                        add("""tvg-logo="${ch.logo.replace("\"", "")}"""")
                    }
                    if (ch.group.isNotBlank()) {
                        add("""group-title="${ch.group.replace("\"", "")}"""")
                    }
                    if (!ch.country.isNullOrBlank()) {
                        add("""tvg-country="${ch.country.replace("\"", "")}"""")
                    }
                }.joinToString(" ")
                val attrPrefix = if (attrs.isNotEmpty()) " $attrs" else ""
                sb.append("#EXTINF:-1$attrPrefix,${ch.name}\n")
                if (!ch.referer.isNullOrBlank()) {
                    sb.append("#EXTVLCOPT:http-referrer=${ch.referer}\n")
                }
                if (!ch.userAgent.isNullOrBlank()) {
                    sb.append("#EXTVLCOPT:http-user-agent=${ch.userAgent}\n")
                }
                sb.append("${ch.url}\n")
            }
        }
        return sb.toString()
    }

    private fun findTitleComma(line: String): Int {
        var inQuotes = false
        for (i in line.indices) {
            when (line[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) return i
            }
        }
        return -1
    }

    private fun parseKodiHeaders(raw: String): Triple<String, String?, String?> {
        val pipeIdx = raw.indexOf('|')
        if (pipeIdx < 0) return Triple(raw, null, null)

        val url = raw.substring(0, pipeIdx).trim()
        val headerPart = raw.substring(pipeIdx + 1)
        var referer: String? = null
        var userAgent: String? = null

        for (pair in headerPart.split('&')) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val k = pair.substring(0, eq).trim().lowercase()
            val v = runCatching {
                URLDecoder.decode(pair.substring(eq + 1).trim(), "UTF-8")
            }.getOrDefault(pair.substring(eq + 1).trim())
            when (k) {
                "referer", "referrer" -> referer = v.ifBlank { null }
                "user-agent" -> userAgent = v.ifBlank { null }
            }
        }

        return Triple(url, referer, userAgent)
    }
}
