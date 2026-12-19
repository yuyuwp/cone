package dev.yuyuwp.cone.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import dev.yuyuwp.cone.data.Channel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

data class QualityOption(
    val id: String,
    val label: String,
    val height: Int,
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
)

data class PlaybackSnapshot(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val hasStarted: Boolean = false,
    val isLive: Boolean = false,
    val isSeekable: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val liveBehindMs: Long = 0L,
    val isBehindLive: Boolean = false,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val isMuted: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val repeatEnabled: Boolean = false,
    val errorMessage: String? = null,
    val qualities: List<QualityOption> = listOf(QualityOption("auto", "Auto", 0)),
    val selectedQualityId: String = "auto",
)

@OptIn(UnstableApi::class)
class ConePlayerManager(
    context: Context,
    private val httpClient: OkHttpClient,
    private val onEnded: () -> Unit,
    private val onSavePosition: (channelId: String, positionMs: Long, durationMs: Long) -> Unit,
) {
    companion object {
        const val LIVE_BUFFER_OFFSET_MS = 2_500L
        const val LIVE_LAG_THRESHOLD_MS = 6_000L
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val trackSelector = DefaultTrackSelector(appContext)
    private val window = Timeline.Window()

    val player: ExoPlayer = ExoPlayer.Builder(appContext)
        .setTrackSelector(trackSelector)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    private val _snapshot = MutableStateFlow(PlaybackSnapshot())
    val snapshot: StateFlow<PlaybackSnapshot> = _snapshot.asStateFlow()

    private var activeChannel: Channel? = null
    private var pollJob: Job? = null
    private var lastSavedAt = 0L

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                _snapshot.update { it.copy(isPlaying = true, hasStarted = true, errorMessage = null) }
            } else {
                _snapshot.update { it.copy(isPlaying = false) }
            }
            refreshTimeline()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            _snapshot.update { current ->
                current.copy(
                    isBuffering = buffering,
                    hasStarted = current.hasStarted || playbackState == Player.STATE_READY,
                )
            }
            if (playbackState == Player.STATE_ENDED) {
                onEnded()
            }
            refreshTimeline()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _snapshot.update {
                    it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
                }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            updateQualityList(tracks)
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            refreshTimeline()
        }

        override fun onPlayerError(error: PlaybackException) {
            val message = when (error.errorCode) {
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                    "Network error: unable to reach the stream server."
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                    "Stream rejected the request (geo-blocked, offline, or requires authentication)."
                PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ->
                    "Unsupported or malformed stream format."
                else -> error.localizedMessage ?: "This stream couldn't start."
            }
            _snapshot.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = message,
                )
            }
        }
    }

    init {
        player.addListener(listener)
        startPolling()
    }

    fun playChannel(channel: Channel, resumePositionMs: Long? = null, autoPlay: Boolean = true) {
        activeChannel = channel

        val headers = buildMap {
            put("User-Agent", channel.userAgent?.takeIf { it.isNotBlank() } ?: "Cone/1.0 (Android)")
            channel.referer?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
        }

        val dataSourceFactory = OkHttpDataSource.Factory(httpClient)
            .setDefaultRequestProperties(headers)

        val mediaItemBuilder = MediaItem.Builder()
            .setUri(Uri.parse(channel.url))

        if (channel.isHls) {
            mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        } else if (channel.isDash) {
            mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
        }

        val mediaSource = DefaultMediaSourceFactory(dataSourceFactory)
            .createMediaSource(mediaItemBuilder.build())

        trackSelector.parameters = trackSelector.buildUponParameters()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .build()

        _snapshot.update {
            it.copy(
                hasStarted = autoPlay,
                isBuffering = autoPlay,
                isLive = channel.live,
                isBehindLive = false,
                liveBehindMs = 0L,
                videoWidth = 0,
                videoHeight = 0,
                errorMessage = null,
                qualities = listOf(QualityOption("auto", "Auto", 0)),
                selectedQualityId = "auto",
            )
        }

        player.setMediaSource(mediaSource)
        if (!channel.live && resumePositionMs != null && resumePositionMs > 3_000L) {
            player.seekTo(resumePositionMs)
        }
        player.prepare()
        player.playWhenReady = autoPlay
    }

    fun togglePlayPause() {
        if (player.playbackState == Player.STATE_IDLE && activeChannel != null) {
            playChannel(activeChannel!!, autoPlay = true)
            return
        }
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
    }

    fun pause() {
        player.pause()
    }

    fun retry() {
        activeChannel?.let { playChannel(it, autoPlay = true) }
    }

    fun seekTo(positionMs: Long) {
        val maxPos = if (player.isCurrentMediaItemLive) {
            liveTargetPositionMs()
        } else {
            player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: Long.MAX_VALUE
        }
        player.seekTo(positionMs.coerceIn(0L, maxPos))
        refreshTimeline()
    }

    fun seekBy(deltaMs: Long) {
        seekTo(player.currentPosition + deltaMs)
    }

    fun jumpToLive() {
        if (!player.isCurrentMediaItemLive) return
        val target = liveTargetPositionMs()
        if (target > 0L) {
            player.seekTo(target)
        } else {
            player.seekToDefaultPosition()
        }
        player.play()
        refreshTimeline()
    }

    fun toggleMute() {
        val nextMuted = !_snapshot.value.isMuted
        player.volume = if (nextMuted) 0f else 1f
        _snapshot.update { it.copy(isMuted = nextMuted) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        player.playbackParameters = PlaybackParameters(clamped)
        _snapshot.update { it.copy(playbackSpeed = clamped) }
    }

    fun setRepeat(enabled: Boolean) {
        player.repeatMode = if (enabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        _snapshot.update { it.copy(repeatEnabled = enabled) }
    }

    fun selectQuality(option: QualityOption) {
        val builder = trackSelector.buildUponParameters()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)

        if (option.id != "auto" && option.groupIndex >= 0 && option.trackIndex >= 0) {
            val groups = player.currentTracks.groups
            if (option.groupIndex < groups.size) {
                val mediaTrackGroup = groups[option.groupIndex].mediaTrackGroup
                builder.addOverride(TrackSelectionOverride(mediaTrackGroup, listOf(option.trackIndex)))
            }
        }
        trackSelector.parameters = builder.build()
        _snapshot.update { it.copy(selectedQualityId = option.id) }
    }

    fun release() {
        pollJob?.cancel()
        player.removeListener(listener)
        player.release()
        scope.cancel()
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                refreshTimeline()
                val ch = activeChannel
                if (ch != null && !player.isCurrentMediaItemLive && player.isPlaying) {
                    val now = System.currentTimeMillis()
                    if (now - lastSavedAt >= 5_000L) {
                        lastSavedAt = now
                        val dur = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
                        onSavePosition(ch.id, player.currentPosition, dur)
                    }
                }
                delay(500L)
            }
        }
    }

    private fun liveTargetPositionMs(): Long {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return 0L
        timeline.getWindow(player.currentMediaItemIndex, window)
        val duration = window.durationMs.takeIf { it != C.TIME_UNSET && it > 0L } ?: return 0L
        val safeMax = (duration - minOf(LIVE_BUFFER_OFFSET_MS, duration / 4)).coerceAtLeast(0L)
        val defaultPos = window.defaultPositionMs
        return if (defaultPos != C.TIME_UNSET && defaultPos in 0L..safeMax) {
            defaultPos
        } else {
            safeMax
        }
    }

    private fun refreshTimeline() {
        val timeline = player.currentTimeline
        val hasWindow = !timeline.isEmpty
        val live = if (hasWindow) {
            timeline.getWindow(player.currentMediaItemIndex, window)
            window.isLive
        } else {
            activeChannel?.live == true
        }

        val duration = if (hasWindow && window.durationMs != C.TIME_UNSET && window.durationMs > 0L) {
            window.durationMs
        } else {
            player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        }

        val seekable = hasWindow && window.isSeekable && duration > 1_000L
        val pos = player.currentPosition.coerceAtLeast(0L)
        val buffered = player.bufferedPosition.coerceAtLeast(pos)

        val liveTarget = if (live && seekable) liveTargetPositionMs() else 0L
        val behindMs = if (live && seekable) (liveTarget - pos).coerceAtLeast(0L) else 0L
        val isBehind = live && seekable && behindMs > LIVE_LAG_THRESHOLD_MS

        _snapshot.update { current ->
            current.copy(
                isLive = live,
                isSeekable = seekable,
                positionMs = pos,
                durationMs = duration,
                bufferedPositionMs = buffered,
                liveBehindMs = behindMs,
                isBehindLive = isBehind,
            )
        }
    }

    private fun updateQualityList(tracks: Tracks) {
        val options = mutableListOf(QualityOption("auto", "Auto", 0))
        val seenHeights = mutableSetOf<Int>()

        tracks.groups.forEachIndexed { groupIdx, group ->
            if (group.type == C.TRACK_TYPE_VIDEO) {
                for (trackIdx in 0 until group.length) {
                    if (!group.isTrackSupported(trackIdx)) continue
                    val format = group.getTrackFormat(trackIdx)
                    val h = format.height
                    if (h > 0 && seenHeights.add(h)) {
                        options += QualityOption(
                            id = "${groupIdx}_${trackIdx}",
                            label = "${h}p",
                            height = h,
                            groupIndex = groupIdx,
                            trackIndex = trackIdx,
                        )
                    }
                }
            }
        }

        val sorted = listOf(options.first()) + options.drop(1).sortedByDescending { it.height }
        _snapshot.update { it.copy(qualities = sorted) }
    }
}
