package dev.yuyuwp.cone.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.yuyuwp.cone.data.Channel
import dev.yuyuwp.cone.data.ConeRepository
import dev.yuyuwp.cone.data.ConeState
import dev.yuyuwp.cone.data.M3uParser
import dev.yuyuwp.cone.data.PlayerPrefs
import dev.yuyuwp.cone.data.Playlist
import dev.yuyuwp.cone.data.StarterData
import dev.yuyuwp.cone.data.VideoFitMode
import dev.yuyuwp.cone.player.ConePlayerManager
import dev.yuyuwp.cone.player.PlaybackSnapshot
import dev.yuyuwp.cone.player.QualityOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class ChannelFilter { ALL, FAVORITES, RECENT }

enum class AppTab { PLAYER, PLAYLISTS, SETTINGS }

data class ConeUiState(
    val isLoaded: Boolean = false,
    val activeTab: AppTab = AppTab.PLAYER,
    val playlists: List<Playlist> = emptyList(),
    val allChannels: List<Channel> = emptyList(),
    val filteredChannels: List<Channel> = emptyList(),
    val categories: List<String> = emptyList(),
    val selectedPlaylistId: String = "all",
    val selectedCategory: String = "all",
    val filter: ChannelFilter = ChannelFilter.ALL,
    val searchQuery: String = "",
    val selectedChannel: Channel? = null,
    val favorites: Set<String> = emptySet(),
    val prefs: PlayerPrefs = PlayerPrefs(),
    val playback: PlaybackSnapshot = PlaybackSnapshot(),
    val isImporting: Boolean = false,
    val toastMessage: String? = null,
)

private data class FilterState(
    val activeTab: AppTab = AppTab.PLAYER,
    val selectedPlaylistId: String = "all",
    val selectedCategory: String = "all",
    val filter: ChannelFilter = ChannelFilter.ALL,
    val searchQuery: String = "",
    val isImporting: Boolean = false,
    val toastMessage: String? = null,
)

class ConeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ConeRepository(application)
    private val coneState = MutableStateFlow(ConeState())
    private val isLoaded = MutableStateFlow(false)
    private val filterState = MutableStateFlow(FilterState())

    val playerManager = ConePlayerManager(
        context = application,
        httpClient = repository.httpClient,
        onEnded = {
            if (coneState.value.prefs.autoNext) {
                nextChannel()
            }
        },
        onSavePosition = { channelId, posMs, durMs ->
            if (coneState.value.prefs.rememberPosition && durMs > 10_000L && posMs < durMs - 5_000L) {
                updateState { it.copy(positions = it.positions + (channelId to posMs)) }
            }
        },
    )

    val uiState: StateFlow<ConeUiState> = combine(
        coneState,
        filterState,
        playerManager.snapshot,
        isLoaded,
    ) { state, ui, playback, loaded ->
        val playlistScoped = if (ui.selectedPlaylistId == "all") {
            state.playlists.flatMap { it.channels }
        } else {
            state.playlists.find { it.id == ui.selectedPlaylistId }?.channels.orEmpty()
        }

        val allChannels = state.playlists.flatMap { it.channels }
        val categories = playlistScoped.map { it.group }.distinct().sorted()
        val activeCategory = if (ui.selectedCategory in categories) ui.selectedCategory else "all"

        val query = ui.searchQuery.trim()
        val filtered = playlistScoped.asSequence()
            .filter { ch ->
                when (ui.filter) {
                    ChannelFilter.ALL -> true
                    ChannelFilter.FAVORITES -> ch.id in state.favorites
                    ChannelFilter.RECENT -> ch.id in state.history
                }
            }
            .filter { ch -> activeCategory == "all" || ch.group == activeCategory }
            .filter { ch ->
                query.isEmpty() ||
                    ch.name.contains(query, ignoreCase = true) ||
                    ch.group.contains(query, ignoreCase = true) ||
                    (ch.credit?.contains(query, ignoreCase = true) == true)
            }
            .let { seq ->
                if (ui.filter == ChannelFilter.RECENT) {
                    seq.sortedByDescending { state.history[it.id] ?: 0L }
                } else {
                    seq
                }
            }
            .toList()

        val selected = allChannels.find { it.id == state.selectedChannelId }
            ?: allChannels.firstOrNull()

        ConeUiState(
            isLoaded = loaded,
            activeTab = ui.activeTab,
            playlists = state.playlists,
            allChannels = allChannels,
            filteredChannels = filtered,
            categories = categories,
            selectedPlaylistId = ui.selectedPlaylistId,
            selectedCategory = activeCategory,
            filter = ui.filter,
            searchQuery = ui.searchQuery,
            selectedChannel = selected,
            favorites = state.favorites,
            prefs = state.prefs,
            playback = playback,
            isImporting = ui.isImporting,
            toastMessage = ui.toastMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ConeUiState(),
    )

    init {
        viewModelScope.launch {
            val loaded = repository.loadState()
            coneState.value = loaded
            playerManager.setPlaybackSpeed(loaded.prefs.playbackSpeed)
            playerManager.setRepeat(loaded.prefs.loop)
            isLoaded.value = true

            val initial = loaded.playlists.flatMap { it.channels }
                .find { it.id == loaded.selectedChannelId }
                ?: loaded.playlists.firstOrNull()?.channels?.firstOrNull()

            if (initial != null) {
                val resume = if (loaded.prefs.rememberPosition) loaded.positions[initial.id] else null
                playerManager.playChannel(initial, resumePositionMs = resume, autoPlay = false)
            }
        }
    }

    fun selectTab(tab: AppTab) {
        filterState.update { it.copy(activeTab = tab) }
    }

    fun setSearchQuery(query: String) {
        filterState.update { it.copy(searchQuery = query) }
    }

    fun setFilter(filter: ChannelFilter) {
        filterState.update { it.copy(filter = filter) }
    }

    fun setSelectedPlaylist(playlistId: String) {
        filterState.update { it.copy(selectedPlaylistId = playlistId, selectedCategory = "all") }
    }

    fun setSelectedCategory(category: String) {
        filterState.update { it.copy(selectedCategory = category) }
    }

    fun selectChannel(channel: Channel, autoPlay: Boolean = true) {
        val now = System.currentTimeMillis()
        updateState {
            it.copy(
                selectedChannelId = channel.id,
                history = it.history + (channel.id to now),
            )
        }
        val resume = if (coneState.value.prefs.rememberPosition) coneState.value.positions[channel.id] else null
        playerManager.playChannel(channel, resumePositionMs = resume, autoPlay = autoPlay)
    }

    fun nextChannel() {
        val list = uiState.value.filteredChannels.ifEmpty { uiState.value.allChannels }
        if (list.isEmpty()) return
        val currentId = uiState.value.selectedChannel?.id
        val idx = list.indexOfFirst { it.id == currentId }
        val next = list[(idx + 1).mod(list.size)]
        selectChannel(next, autoPlay = true)
    }

    fun previousChannel() {
        val list = uiState.value.filteredChannels.ifEmpty { uiState.value.allChannels }
        if (list.isEmpty()) return
        val currentId = uiState.value.selectedChannel?.id
        val idx = list.indexOfFirst { it.id == currentId }
        val prev = list[(if (idx <= 0) list.lastIndex else idx - 1)]
        selectChannel(prev, autoPlay = true)
    }

    fun toggleFavorite(channelId: String) {
        updateState { state ->
            val next = if (channelId in state.favorites) {
                state.favorites - channelId
            } else {
                state.favorites + channelId
            }
            state.copy(favorites = next)
        }
    }

    fun importPlaylistFromUrl(url: String, customName: String = "") {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return
        filterState.update { it.copy(isImporting = true) }
        viewModelScope.launch {
            runCatching {
                val text = repository.fetchUrlText(cleanUrl)
                val id = "pl-${UUID.randomUUID().toString().take(8)}"
                val parsed = M3uParser.parse(text, playlistId = id)
                if (parsed.isEmpty()) error("No playable streams found in playlist.")
                val name = customName.trim().ifBlank {
                    cleanUrl.substringAfter("://").substringBefore('/').ifBlank { "Imported playlist" }
                }
                Playlist(id = id, name = name, kind = "url", sourceUrl = cleanUrl, channels = parsed)
            }.onSuccess { playlist ->
                updateState { it.copy(playlists = it.playlists + playlist) }
                filterState.update {
                    it.copy(
                        isImporting = false,
                        selectedPlaylistId = playlist.id,
                        activeTab = AppTab.PLAYER,
                        toastMessage = "Imported ${playlist.channels.size} channels from ${playlist.name}",
                    )
                }
                playlist.channels.firstOrNull()?.let { selectChannel(it, autoPlay = true) }
            }.onFailure { err ->
                filterState.update {
                    it.copy(
                        isImporting = false,
                        toastMessage = err.message ?: "Failed to load playlist URL.",
                    )
                }
            }
        }
    }

    fun importPlaylistFromText(text: String, name: String) {
        val id = "pl-${UUID.randomUUID().toString().take(8)}"
        val parsed = M3uParser.parse(text, playlistId = id)
        if (parsed.isEmpty()) {
            showToast("No playable streams found in M3U text.")
            return
        }
        val playlist = Playlist(
            id = id,
            name = name.trim().ifBlank { "Imported playlist" },
            kind = "text",
            channels = parsed,
        )
        updateState { it.copy(playlists = it.playlists + playlist) }
        filterState.update {
            it.copy(
                selectedPlaylistId = playlist.id,
                activeTab = AppTab.PLAYER,
                toastMessage = "Imported ${parsed.size} channels",
            )
        }
        parsed.firstOrNull()?.let { selectChannel(it, autoPlay = true) }
    }

    fun addSingleStream(name: String, url: String, group: String) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return
        val cleanName = name.trim().ifBlank { "Custom stream" }
        val cleanGroup = group.trim().ifBlank { "Custom" }
        val channel = Channel(
            id = "ch-${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            url = cleanUrl,
            group = cleanGroup,
            format = if (cleanUrl.contains(".m3u8", true)) "hls" else "auto",
            live = cleanUrl.contains(".m3u8", true),
        )
        updateState { state ->
            val existingCustom = state.playlists.find { it.id == "custom" }
            val playlists = if (existingCustom != null) {
                state.playlists.map {
                    if (it.id == "custom") it.copy(channels = it.channels + channel) else it
                }
            } else {
                state.playlists + Playlist(
                    id = "custom",
                    name = "My streams",
                    kind = "custom",
                    channels = listOf(channel),
                )
            }
            state.copy(playlists = playlists)
        }
        selectChannel(channel, autoPlay = true)
        filterState.update { it.copy(activeTab = AppTab.PLAYER, toastMessage = "Added $cleanName") }
    }

    fun deletePlaylist(playlistId: String) {
        updateState { state ->
            val remaining = state.playlists.filterNot { it.id == playlistId }
            val nextPlaylists = remaining.ifEmpty { listOf(StarterData.playlist) }
            state.copy(playlists = nextPlaylists)
        }
        if (filterState.value.selectedPlaylistId == playlistId) {
            filterState.update { it.copy(selectedPlaylistId = "all") }
        }
        showToast("Playlist removed")
    }

    fun exportM3uText(): String = M3uParser.export(coneState.value.playlists)

    fun updatePrefs(transform: (PlayerPrefs) -> PlayerPrefs) {
        updateState { state ->
            val next = transform(state.prefs)
            playerManager.setPlaybackSpeed(next.playbackSpeed)
            playerManager.setRepeat(next.loop)
            state.copy(prefs = next)
        }
    }

    fun setFitMode(mode: VideoFitMode) = updatePrefs { it.copy(fitMode = mode) }

    fun toggleLoop() = updatePrefs { it.copy(loop = !it.loop) }

    fun selectQuality(option: QualityOption) = playerManager.selectQuality(option)

    fun showToast(message: String) {
        filterState.update { it.copy(toastMessage = message) }
    }

    fun clearToast() {
        filterState.update { it.copy(toastMessage = null) }
    }

    private fun updateState(transform: (ConeState) -> ConeState) {
        val next = transform(coneState.value)
        coneState.value = next
        viewModelScope.launch { repository.saveState(next) }
    }

    override fun onCleared() {
        super.onCleared()
        playerManager.release()
    }
}
