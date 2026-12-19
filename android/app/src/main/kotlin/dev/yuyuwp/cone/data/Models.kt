package dev.yuyuwp.cone.data

import kotlinx.serialization.Serializable

@Serializable
data class Channel(
    val id: String,
    val name: String,
    val url: String,
    val group: String = "Uncategorized",
    val logo: String? = null,
    val format: String = "auto",
    val credit: String? = null,
    val site: String? = null,
    val country: String? = null,
    val referer: String? = null,
    val userAgent: String? = null,
    val demo: Boolean = false,
    val live: Boolean = false,
) {
    val isHls: Boolean
        get() = format == "hls" ||
            url.contains(".m3u8", ignoreCase = true) ||
            url.contains("format/applehttp", ignoreCase = true)

    val isDash: Boolean
        get() = format == "dash" || url.contains(".mpd", ignoreCase = true)

    val monogram: String
        get() {
            val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                words.size >= 2 -> "${words[0].first()}${words[1].first()}".uppercase()
                words.size == 1 -> words[0].take(2).uppercase()
                else -> "CN"
            }
        }
}

@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val kind: String = "custom", // "demo", "url", "file", "text", "custom"
    val sourceUrl: String? = null,
    val rev: Int = 1,
    val channels: List<Channel> = emptyList(),
)

@Serializable
enum class VideoFitMode {
    CONTAIN,
    COVER,
    FILL,
}

@Serializable
data class PlayerPrefs(
    val autoNext: Boolean = false,
    val rememberPosition: Boolean = true,
    val fitMode: VideoFitMode = VideoFitMode.CONTAIN,
    val playbackSpeed: Float = 1.0f,
    val loop: Boolean = false,
    val keepScreenOn: Boolean = true,
)

@Serializable
data class ConeState(
    val version: Int = 1,
    val playlists: List<Playlist> = listOf(StarterData.playlist),
    val favorites: Set<String> = emptySet(),
    val history: Map<String, Long> = emptyMap(),
    val positions: Map<String, Long> = emptyMap(),
    val selectedChannelId: String = StarterData.DEFAULT_CHANNEL_ID,
    val prefs: PlayerPrefs = PlayerPrefs(),
)
