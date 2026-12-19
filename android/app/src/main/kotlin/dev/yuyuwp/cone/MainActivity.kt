package dev.yuyuwp.cone

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yuyuwp.cone.ui.ConeApp
import dev.yuyuwp.cone.ui.ConeViewModel
import dev.yuyuwp.cone.ui.theme.ConeTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ConeViewModel by viewModels()
    private var isFullscreen by mutableStateOf(false)
    private var isInPip by mutableStateOf(false)

    private val openM3uLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.onSuccess { text ->
            if (!text.isNullOrBlank()) {
                val name = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Imported file"
                viewModel.importPlaylistFromText(text, name)
            } else {
                viewModel.showToast("Selected file is empty.")
            }
        }.onFailure {
            viewModel.showToast("Could not read playlist file.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(state.prefs.keepScreenOn, state.playback.isPlaying) {
                if (state.prefs.keepScreenOn && state.playback.isPlaying) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            ConeTheme {
                ConeApp(
                    viewModel = viewModel,
                    isFullscreen = isFullscreen,
                    isInPip = isInPip,
                    onToggleFullscreen = { setFullscreenMode(!isFullscreen) },
                    onEnterPip = { enterPipMode() },
                    onImportFileClick = {
                        openM3uLauncher.launch(arrayOf("*/*"))
                    },
                    onExportM3u = {
                        val exported = viewModel.exportM3uText()
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Cone playlists backup (M3U)")
                            putExtra(Intent.EXTRA_TEXT, exported)
                        }
                        startActivity(Intent.createChooser(shareIntent, "Export Cone M3U playlist"))
                    },
                )
            }
        }
    }

    private fun setFullscreenMode(enable: Boolean) {
        isFullscreen = enable
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (enable) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    private fun enterPipMode() {
        val snap = viewModel.playerManager.snapshot.value
        val ratio = if (snap.videoWidth > 0 && snap.videoHeight > 0) {
            Rational(snap.videoWidth, snap.videoHeight)
        } else {
            Rational(16, 9)
        }
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .build()
        enterPictureInPictureMode(params)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPip = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (viewModel.playerManager.snapshot.value.isPlaying) {
            enterPipMode()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isInPictureInPictureMode) {
            viewModel.playerManager.pause()
        }
    }
}
