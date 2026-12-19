package dev.yuyuwp.cone.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

class ConeRepository(context: Context) {

    private val appContext = context.applicationContext
    private val stateFile = File(appContext.filesDir, "cone_state.json")

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun loadState(): ConeState = withContext(Dispatchers.IO) {
        if (!stateFile.exists()) {
            return@withContext ConeState()
        }
        runCatching {
            val loaded = json.decodeFromString(ConeState.serializer(), stateFile.readText())
            syncStarterPlaylist(loaded)
        }.getOrElse {
            ConeState()
        }
    }

    suspend fun saveState(state: ConeState) = withContext(Dispatchers.IO) {
        runCatching {
            val temp = File(appContext.filesDir, "cone_state.json.tmp")
            temp.writeText(json.encodeToString(ConeState.serializer(), state))
            temp.renameTo(stateFile)
        }
    }

    suspend fun fetchUrlText(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url.trim())
            .header("User-Agent", "Cone/1.0 (Android)")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code}: ${response.message}")
            }
            response.body?.string() ?: error("Empty response body")
        }
    }

    private fun syncStarterPlaylist(state: ConeState): ConeState {
        val existingStarter = state.playlists.find { it.id == StarterData.PLAYLIST_ID }
        if (existingStarter != null && existingStarter.rev < StarterData.REVISION) {
            val updated = state.playlists.map {
                if (it.id == StarterData.PLAYLIST_ID) StarterData.playlist else it
            }
            return state.copy(playlists = updated)
        }
        return state
    }
}
