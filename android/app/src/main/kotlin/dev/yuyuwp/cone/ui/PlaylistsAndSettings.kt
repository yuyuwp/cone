package dev.yuyuwp.cone.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yuyuwp.cone.BuildConfig
import dev.yuyuwp.cone.data.PlayerPrefs
import dev.yuyuwp.cone.data.Playlist
import dev.yuyuwp.cone.data.StarterData
import dev.yuyuwp.cone.data.VideoFitMode
import dev.yuyuwp.cone.ui.theme.ConeAsh
import dev.yuyuwp.cone.ui.theme.ConeBorder
import dev.yuyuwp.cone.ui.theme.ConeCard
import dev.yuyuwp.cone.ui.theme.ConeDarkOnOrange
import dev.yuyuwp.cone.ui.theme.ConeLine
import dev.yuyuwp.cone.ui.theme.ConeMuted
import dev.yuyuwp.cone.ui.theme.ConeOrange
import dev.yuyuwp.cone.ui.theme.ConePanel
import dev.yuyuwp.cone.ui.theme.ConeSignal
import dev.yuyuwp.cone.ui.theme.ConeStage

@Composable
fun PlaylistsScreen(
    playlists: List<Playlist>,
    isImporting: Boolean,
    onImportUrl: (url: String, name: String) -> Unit,
    onImportText: (text: String, name: String) -> Unit,
    onImportFileClick: () -> Unit,
    onAddSingleStream: (name: String, url: String, group: String) -> Unit,
    onSelectPlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onExportM3u: () -> Unit,
) {
    var mode by remember { mutableIntStateOf(0) } // 0=URL, 1=Text, 2=Single stream
    var urlInput by remember { mutableStateOf("") }
    var nameInput by remember { mutableStateOf("") }
    var m3uText by remember { mutableStateOf("") }
    var streamGroup by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ConeStage),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Playlists", color = ConeSignal, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text("Import M3U/M3U8 playlists or add a stream URL", color = ConeAsh, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onExportM3u,
                    border = androidx.compose.foundation.BorderStroke(1.dp, ConeBorder),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, tint = ConeSignal, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export M3U", color = ConeSignal, fontSize = 11.sp)
                }
            }
        }

        // Import card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ConePanel)
                    .border(1.dp, ConeLine, RoundedCornerShape(10.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF151515))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SegmentButton("URL", mode == 0, Modifier.weight(1f)) { mode = 0 }
                    SegmentButton("Paste M3U", mode == 1, Modifier.weight(1f)) { mode = 1 }
                    SegmentButton("Single stream", mode == 2, Modifier.weight(1f)) { mode = 2 }
                }

                when (mode) {
                    0 -> {
                        ConeField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            placeholder = "https://example.com/playlist.m3u8",
                            label = "Playlist URL",
                        )
                        ConeField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            placeholder = "Optional playlist name",
                            label = "Name (optional)",
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    onImportUrl(urlInput, nameInput)
                                    urlInput = ""
                                    nameInput = ""
                                },
                                enabled = urlInput.isNotBlank() && !isImporting,
                                colors = ButtonDefaults.buttonColors(containerColor = ConeOrange, contentColor = ConeDarkOnOrange),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                if (isImporting) {
                                    CircularProgressIndicator(color = ConeDarkOnOrange, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                } else {
                                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Import URL", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            OutlinedButton(
                                onClick = onImportFileClick,
                                border = androidx.compose.foundation.BorderStroke(1.dp, ConeBorder),
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = ConeSignal, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open file", color = ConeSignal, fontSize = 12.sp)
                            }
                        }

                        // Quick shortcut for iptv-org
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x0DFFFFFF))
                                .clickable(enabled = !isImporting) {
                                    onImportUrl("https://iptv-org.github.io/iptv/index.m3u", "iptv-org")
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.Public, contentDescription = null, tint = ConeOrange, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Load iptv-org public playlist", color = ConeSignal, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Text("Thousands of free public channels worldwide", color = ConeAsh, fontSize = 10.sp)
                            }
                        }
                    }

                    1 -> {
                        ConeField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            placeholder = "My playlist",
                            label = "Playlist name",
                        )
                        ConeField(
                            value = m3uText,
                            onValueChange = { m3uText = it },
                            placeholder = "#EXTM3U\n#EXTINF:-1 group-title=\"News\",Channel\nhttps://example.com/live.m3u8",
                            label = "M3U content",
                            singleLine = false,
                            minLines = 4,
                        )
                        Button(
                            onClick = {
                                onImportText(m3uText, nameInput)
                                m3uText = ""
                                nameInput = ""
                            },
                            enabled = m3uText.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = ConeOrange, contentColor = ConeDarkOnOrange),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.TextSnippet, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import M3U text", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    2 -> {
                        ConeField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            placeholder = "Channel name",
                            label = "Name",
                        )
                        ConeField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            placeholder = "https://example.com/live.m3u8",
                            label = "Stream URL",
                        )
                        ConeField(
                            value = streamGroup,
                            onValueChange = { streamGroup = it },
                            placeholder = "News, Sports, Movies…",
                            label = "Category (optional)",
                        )
                        Button(
                            onClick = {
                                onAddSingleStream(nameInput, urlInput, streamGroup)
                                nameInput = ""
                                urlInput = ""
                                streamGroup = ""
                            },
                            enabled = urlInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = ConeOrange, contentColor = ConeDarkOnOrange),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add stream", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "YOUR PLAYLISTS (${playlists.size})",
                color = ConeMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
            )
        }

        items(playlists, key = { it.id }) { pl ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ConePanel)
                    .border(1.dp, ConeLine, RoundedCornerShape(10.dp))
                    .clickable { onSelectPlaylist(pl.id) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(pl.name, color = ConeSignal, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${pl.channels.size} channels · ${pl.kind}",
                        color = ConeAsh,
                        fontSize = 11.sp,
                    )
                }
                if (pl.id != StarterData.PLAYLIST_ID) {
                    IconButton(onClick = { onDeletePlaylist(pl.id) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist", tint = ConeAsh, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    prefs: PlayerPrefs,
    onUpdatePrefs: ((PlayerPrefs) -> PlayerPrefs) -> Unit,
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ConeStage),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Settings", color = ConeSignal, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text("Playback and player preferences", color = ConeAsh, fontSize = 12.sp)
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ConePanel)
                    .border(1.dp, ConeLine, RoundedCornerShape(10.dp)),
            ) {
                SettingToggleRow(
                    title = "Auto-play next channel",
                    subtitle = "Automatically advance when a non-live video finishes",
                    checked = prefs.autoNext,
                    onCheckedChange = { v -> onUpdatePrefs { it.copy(autoNext = v) } },
                )
                HorizontalDivider(color = ConeLine)
                SettingToggleRow(
                    title = "Remember playback position",
                    subtitle = "Resume VOD streams where you left off",
                    checked = prefs.rememberPosition,
                    onCheckedChange = { v -> onUpdatePrefs { it.copy(rememberPosition = v) } },
                )
                HorizontalDivider(color = ConeLine)
                SettingToggleRow(
                    title = "Keep screen awake",
                    subtitle = "Prevent the display from sleeping while playing",
                    checked = prefs.keepScreenOn,
                    onCheckedChange = { v -> onUpdatePrefs { it.copy(keepScreenOn = v) } },
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ConePanel)
                    .border(1.dp, ConeLine, RoundedCornerShape(10.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Video fit mode", color = ConeSignal, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF151515))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SegmentButton("Fit", prefs.fitMode == VideoFitMode.CONTAIN, Modifier.weight(1f)) {
                        onUpdatePrefs { it.copy(fitMode = VideoFitMode.CONTAIN) }
                    }
                    SegmentButton("Zoom", prefs.fitMode == VideoFitMode.COVER, Modifier.weight(1f)) {
                        onUpdatePrefs { it.copy(fitMode = VideoFitMode.COVER) }
                    }
                    SegmentButton("Stretch", prefs.fitMode == VideoFitMode.FILL, Modifier.weight(1f)) {
                        onUpdatePrefs { it.copy(fitMode = VideoFitMode.FILL) }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text("Playback speed", color = ConeSignal, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF151515))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                        val label = if (spd == 1.0f) "1×" else "${spd}×"
                        SegmentButton(label, prefs.playbackSpeed == spd, Modifier.weight(1f)) {
                            onUpdatePrefs { it.copy(playbackSpeed = spd) }
                        }
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ConePanel)
                    .border(1.dp, ConeLine, RoundedCornerShape(10.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConeMark(size = 24.dp)
                    Text("Cone for Android", color = ConeSignal, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Text("v${BuildConfig.VERSION_NAME}", color = ConeAsh, fontSize = 11.sp)
                }
                Text(
                    text = "Private, open-source M3U & IPTV player powered by Media3 ExoPlayer. Streams play directly from their broadcasters with no account or tracking.",
                    color = ConeAsh,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/yuyuwp/cone")))
                        },
                        border = androidx.compose.foundation.BorderStroke(1.dp, ConeBorder),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text("GitHub", color = ConeSignal, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://cone.htmlhost.co")))
                        },
                        border = androidx.compose.foundation.BorderStroke(1.dp, ConeBorder),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text("Web player", color = ConeSignal, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = ConeSignal, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = ConeAsh, fontSize = 11.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = ConeOrange,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color(0xFF4B4B4B),
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

@Composable
fun SegmentButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) Color(0xFF353535) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else ConeAsh,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun ConeField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    label: String,
    singleLine: Boolean = true,
    minLines: Int = 1,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = Color(0xFFBBBBBB), fontSize = 11.sp, fontWeight = FontWeight.Medium)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, color = ConeMuted, fontSize = 12.sp) },
            singleLine = singleLine,
            minLines = minLines,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color(0xFF191919),
                unfocusedContainerColor = Color(0xFF191919),
                focusedBorderColor = ConeOrange,
                unfocusedBorderColor = ConeBorder,
                focusedTextColor = ConeSignal,
                unfocusedTextColor = ConeSignal,
                cursorColor = ConeOrange,
            ),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
