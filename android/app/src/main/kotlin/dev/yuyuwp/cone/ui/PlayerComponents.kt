package dev.yuyuwp.cone.ui

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.ImageLoader
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import dev.yuyuwp.cone.data.Channel
import dev.yuyuwp.cone.data.VideoFitMode
import dev.yuyuwp.cone.player.PlaybackSnapshot
import dev.yuyuwp.cone.player.QualityOption
import dev.yuyuwp.cone.ui.theme.ConeAsh
import dev.yuyuwp.cone.ui.theme.ConeBorder
import dev.yuyuwp.cone.ui.theme.ConeCard
import dev.yuyuwp.cone.ui.theme.ConeDarkOnOrange
import dev.yuyuwp.cone.ui.theme.ConeLine
import dev.yuyuwp.cone.ui.theme.ConeMuted
import dev.yuyuwp.cone.ui.theme.ConeOrange
import dev.yuyuwp.cone.ui.theme.ConeOrangeLight
import dev.yuyuwp.cone.ui.theme.ConePanel
import dev.yuyuwp.cone.ui.theme.ConeSignal

@Composable
fun ConeMark(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Canvas(modifier = modifier.size(size)) {
        val sx = this.size.width / 48f
        val sy = this.size.height / 48f

        val body = Path().apply {
            moveTo(21f * sx, 5f * sy)
            lineTo(27f * sx, 5f * sy)
            lineTo(39f * sx, 38f * sy)
            lineTo(9f * sx, 38f * sy)
            close()
        }
        drawPath(body, ConeOrange)

        val stripe1 = Path().apply {
            moveTo(18f * sx, 15f * sy)
            lineTo(30f * sx, 15f * sy)
            lineTo(33f * sx, 22f * sy)
            lineTo(15f * sx, 22f * sy)
            close()
        }
        drawPath(stripe1, Color(0xFFFFF1DC))

        val stripe2 = Path().apply {
            moveTo(12f * sx, 30f * sy)
            lineTo(36f * sx, 30f * sy)
            lineTo(38f * sx, 36f * sy)
            lineTo(10f * sx, 36f * sy)
            close()
        }
        drawPath(stripe2, Color(0xFFFFF1DC))

        drawRoundRect(
            color = ConeOrange,
            topLeft = Offset(5f * sx, 37f * sy),
            size = androidx.compose.ui.geometry.Size(38f * sx, 6f * sy),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f * sx, 3f * sy),
        )
    }
}

@Composable
fun rememberConeImageLoader(): ImageLoader {
    val context = LocalContext.current
    return remember(context) {
        ImageLoader.Builder(context)
            .components {
                add(SvgDecoder.Factory())
            }
            .build()
    }
}

@Composable
fun ChannelAvatar(
    channel: Channel,
    imageLoader: ImageLoader,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    accent: Boolean = false,
) {
    val shape = RoundedCornerShape(9.dp)
    val bgColor = if (accent) ConeOrange.copy(alpha = 0.12f) else Color(0x12FFFFFF)
    val borderColor = if (accent) ConeOrange.copy(alpha = 0.25f) else ConeLine

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (!channel.logo.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(channel.logo)
                    .crossfade(true)
                    .build(),
                imageLoader = imageLoader,
                contentDescription = channel.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                error = {
                    MonogramText(channel.monogram, accent)
                },
                loading = {
                    MonogramText(channel.monogram, accent)
                },
            )
        } else {
            MonogramText(channel.monogram, accent)
        }
    }
}

@Composable
private fun MonogramText(text: String, accent: Boolean) {
    Text(
        text = text,
        color = if (accent) ConeOrange else Color(0xFFB8C6B9),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

@OptIn(UnstableApi::class)
@Composable
fun VideoStage(
    player: ExoPlayer,
    channel: Channel?,
    playback: PlaybackSnapshot,
    fitMode: VideoFitMode,
    isFullscreen: Boolean,
    isInPip: Boolean,
    controlsVisible: Boolean,
    onStageTap: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resizeMode = when (fitMode) {
        VideoFitMode.CONTAIN -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        VideoFitMode.COVER -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        VideoFitMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    }

    Box(
        modifier = modifier
            .then(if (isFullscreen || isInPip) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            .background(Color(0xFF090909))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onStageTap,
            ),
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    this.player = player
                    this.resizeMode = resizeMode
                    setShutterBackgroundColor(android.graphics.Color.parseColor("#090909"))
                }
            },
            update = { view ->
                if (view.player !== player) view.player = player
                if (view.resizeMode != resizeMode) view.resizeMode = resizeMode
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Poster backdrop before playback starts
        if (!playback.hasStarted && channel != null && !isInPip) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF212B25), Color(0xFF101914), Color(0xFF090909)),
                        ),
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp),
                ) {
                    Text(
                        text = if (channel.demo) "THE STARTER COLLECTION" else channel.group.uppercase(),
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.4.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = channel.name,
                        color = ConeSignal,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!channel.credit.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${channel.group} · ${channel.credit}",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Top badges (stream kind + resolution)
        if (!isInPip && (controlsVisible || !playback.hasStarted)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (channel != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0x88141414))
                            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(if (playback.isLive) ConeOrange else ConeAsh),
                        )
                        Text(
                            text = when {
                                channel.demo && channel.live -> "FREE LIVE CHANNEL"
                                channel.demo -> "DEMO VIDEO"
                                playback.isLive -> "LIVE STREAM"
                                else -> "YOUR STREAM"
                            },
                            color = ConeSignal,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                        )
                    }
                }

                val resLabel = when {
                    playback.videoHeight > 0 -> "${playback.videoHeight}p"
                    channel?.isHls == true -> "HLS"
                    channel?.isDash == true -> "DASH"
                    else -> "STREAM"
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0x88141414))
                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = resLabel,
                        color = Color(0xFFDDDDDD),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                    )
                }
            }
        }

        // Center Play / Pause button
        if (!isInPip && playback.errorMessage == null && !playback.isBuffering) {
            AnimatedVisibility(
                visible = !playback.hasStarted || !playback.isPlaying || controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(Color(0x66000000))
                        .border(1.dp, Color(0x88FFFFFF), CircleShape)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
        }

        // Buffering spinner
        if (playback.isBuffering && playback.errorMessage == null && !isInPip) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x44000000)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(
                        color = ConeOrange,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(30.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Connecting to stream…",
                        color = ConeSignal,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0x99000000))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }

        // Error overlay
        if (playback.errorMessage != null && !isInPip) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xEB111111))
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "This stream couldn't start",
                        color = ConeSignal,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = playback.errorMessage,
                        color = ConeAsh,
                        fontSize = 12.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ConeOrange,
                            contentColor = ConeDarkOnOrange,
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Try again", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun TransportBar(
    playback: PlaybackSnapshot,
    isFullscreen: Boolean,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onJumpToLive: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleLoop: () -> Unit,
    onSelectQuality: (QualityOption) -> Unit,
    onEnterPip: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var scrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var qualityMenuOpen by remember { mutableStateOf(false) }

    val duration = playback.durationMs.coerceAtLeast(1L)
    val liveProgress = if (playback.isSeekable) {
        (playback.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val sliderValue = if (scrubbing) scrubFraction else liveProgress

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(if (isFullscreen) Color(0xCC121212) else ConePanel)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        val bufferedFraction = if (playback.isSeekable) {
            (playback.bufferedPositionMs.toFloat() / duration.toFloat()).coerceIn(sliderValue, 1f)
        } else {
            0f
        }

        ConeSeekBar(
            progress = sliderValue,
            buffered = bufferedFraction,
            enabled = playback.isSeekable,
            onScrub = { frac ->
                scrubbing = true
                scrubFraction = frac
            },
            onScrubEnd = { frac ->
                scrubbing = false
                if (playback.isSeekable) {
                    onSeekTo((frac * duration).toLong())
                }
            },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                IconButton(onClick = onPrevious, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous channel", tint = ConeAsh, modifier = Modifier.size(19.dp))
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(ConeSignal)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Pause" else "Play",
                        tint = Color(0xFF181818),
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(onClick = onNext, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next channel", tint = ConeAsh, modifier = Modifier.size(19.dp))
                }

                IconButton(
                    onClick = onSeekBack,
                    enabled = playback.isSeekable,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        Icons.Rounded.Replay10,
                        contentDescription = "Back 10 seconds",
                        tint = if (playback.isSeekable) ConeAsh else Color(0xFF444444),
                        modifier = Modifier.size(18.dp),
                    )
                }

                IconButton(
                    onClick = onSeekForward,
                    enabled = playback.isSeekable,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        Icons.Rounded.Forward10,
                        contentDescription = "Forward 10 seconds",
                        tint = if (playback.isSeekable) ConeAsh else Color(0xFF444444),
                        modifier = Modifier.size(18.dp),
                    )
                }

                Spacer(Modifier.width(3.dp))

                // Time readout + Go Live button (orange when live, gray when behind!)
                if (playback.isLive && playback.isSeekable) {
                    if (playback.isBehindLive) {
                        Text(
                            text = "−${formatDuration(playback.liveBehindMs)}",
                            color = Color(0xFFDDDDDD),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    GoLivePill(
                        isBehind = playback.isBehindLive,
                        onClick = onJumpToLive,
                    )
                } else if (playback.isLive) {
                    GoLivePill(isBehind = false, onClick = onJumpToLive)
                } else {
                    Text(
                        text = "${formatDuration(playback.positionMs)} / ${if (playback.durationMs > 0) formatDuration(playback.durationMs) else "--:--"}",
                        color = ConeAsh,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                IconButton(onClick = onToggleMute, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = if (playback.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = if (playback.isMuted) "Unmute" else "Mute",
                        tint = if (playback.isMuted) ConeOrange else ConeAsh,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Box {
                    IconButton(onClick = { qualityMenuOpen = true }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.Rounded.HighQuality,
                            contentDescription = "Stream quality",
                            tint = if (playback.selectedQualityId != "auto") ConeOrange else ConeAsh,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = qualityMenuOpen,
                        onDismissRequest = { qualityMenuOpen = false },
                        containerColor = ConeCard,
                    ) {
                        playback.qualities.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        color = if (option.id == playback.selectedQualityId) ConeOrange else ConeSignal,
                                        fontSize = 12.sp,
                                        fontWeight = if (option.id == playback.selectedQualityId) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    qualityMenuOpen = false
                                    onSelectQuality(option)
                                },
                            )
                        }
                    }
                }

                if (!playback.isLive) {
                    IconButton(onClick = onToggleLoop, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.Rounded.Repeat,
                            contentDescription = "Repeat stream",
                            tint = if (playback.repeatEnabled) ConeOrange else ConeAsh,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                IconButton(onClick = onEnterPip, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Rounded.PictureInPictureAlt,
                        contentDescription = "Picture in picture",
                        tint = ConeAsh,
                        modifier = Modifier.size(18.dp),
                    )
                }

                IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                        tint = ConeAsh,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ConeSeekBar(
    progress: Float,
    buffered: Float,
    enabled: Boolean,
    onScrub: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
) {
    var latestFrac by remember { mutableFloatStateOf(progress) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onScrubEnd(frac)
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        latestFrac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onScrub(latestFrac)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        latestFrac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onScrub(latestFrac)
                    },
                    onDragEnd = { onScrubEnd(latestFrac) },
                    onDragCancel = { onScrubEnd(latestFrac) },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp),
        ) {
            val cy = size.height / 2f
            val trackHeight = 3.5.dp.toPx()
            val radius = trackHeight / 2f
            val w = size.width

            // Base track
            drawRoundRect(
                color = if (enabled) Color(0xFF414141) else Color(0xFF303030),
                topLeft = Offset(0f, cy - radius),
                size = androidx.compose.ui.geometry.Size(w, trackHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
            )
            // Buffered track
            if (enabled && buffered > 0f) {
                drawRoundRect(
                    color = Color(0xFF707070),
                    topLeft = Offset(0f, cy - radius),
                    size = androidx.compose.ui.geometry.Size(w * buffered.coerceIn(0f, 1f), trackHeight),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                )
            }
            // Progress track
            if (enabled && progress > 0f) {
                drawRoundRect(
                    color = ConeOrange,
                    topLeft = Offset(0f, cy - radius),
                    size = androidx.compose.ui.geometry.Size(w * progress.coerceIn(0f, 1f), trackHeight),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                )
            }
            // Thumb
            if (enabled) {
                val thumbX = (w * progress.coerceIn(0f, 1f)).coerceIn(5.dp.toPx(), w - 5.dp.toPx())
                drawCircle(
                    color = ConeOrange,
                    radius = 5.dp.toPx(),
                    center = Offset(thumbX, cy),
                )
            }
        }
    }
}

@Composable
fun GoLivePill(
    isBehind: Boolean,
    onClick: () -> Unit,
) {
    val bgColor = if (isBehind) Color(0x14FFFFFF) else Color(0x22FF8800)
    val borderColor = if (isBehind) Color(0x33FFFFFF) else Color(0x66FF8800)
    val textColor = if (isBehind) ConeAsh else ConeOrangeLight
    val dotColor = if (isBehind) Color(0xFF6F6F6F) else ConeOrange

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = if (isBehind) "Go live" else "Live",
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
        )
    }
}

fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
