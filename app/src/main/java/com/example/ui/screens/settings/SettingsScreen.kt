package com.example.ui.screens.settings

import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.EditOff
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MarkChatUnread
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.data.firebase.authStateFlow
import com.example.data.preferences.VoiceEffectMode
import com.example.data.repository.formatByteSize
import com.example.data.telegram.TelegramAuthState
import com.example.ui.components.IconBadge
import com.example.ui.components.NexagramCard
import com.example.ui.components.NexagramSectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TelegramAvatar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalNexagramColors
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateToAuth: () -> Unit,
    onNavigateToAppearance: () -> Unit,
    onNavigateToMediaManager: () -> Unit,
    onNavigateToCloudSync: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val firebaseUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
    val prefs = uiState.preferences
    val ghost = uiState.effectiveGhostMode
    val ext = LocalNexagramColors.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val clearCacheSuccessMsg = stringResource(R.string.settings_clear_cache_success)

    var showDeleteAllDialog by remember { mutableStateOf(false) }

    val deviceAudioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val displayName = context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "Selected Audio"
            viewModel.setSelectedDeviceAudio(uri.toString(), displayName)
            viewModel.setUseDeviceAudioEnabled(true)
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Device audio selected: $displayName")
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "Account · Appearance · Media · Local Storage",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
            ) {
                // Active Telegram Account & Session Card
                item(key = "account_header") {
                    NexagramSectionHeader(
                        title = "Telegram Account & Session",
                        badge = "${uiState.accounts.size} slot(s)",
                    )
                }

                item(key = "account_card") {
                    NexagramCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val user = uiState.currentUser
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TelegramAvatar(
                                    title = user?.displayName ?: "Nexagram",
                                    localFilePath = user?.avatarLocalPath,
                                    size = 50.dp,
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user?.displayName ?: "Not Signed In",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    )
                                    Text(
                                        text = if (user != null) {
                                            buildString {
                                                if (user.username.isNotBlank()) append("@${user.username} · ")
                                                append(user.maskedPhone)
                                                append(" · ID ${user.userId}")
                                            }
                                        } else {
                                            "Connect with official Telegram TDLib to sync chats."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                StatusPill(
                                    label = if (uiState.authState is TelegramAuthState.Ready) "Active" else "Idle",
                                    dotColor = if (uiState.authState is TelegramAuthState.Ready) ext.verified else ext.pending,
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Button(
                                    onClick = onNavigateToAuth,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_open_auth_button"),
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (user != null) "Manage / Add" else "Sign In")
                                }
                                if (uiState.authState is TelegramAuthState.Ready) {
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.logOutActiveAccount { msg ->
                                                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("settings_logout_button"),
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Log Out")
                                    }
                                }
                            }
                        }
                    }
                }

                // Customization & Media Shortcuts
                item(key = "customization_header") {
                    NexagramSectionHeader(title = "Customization & Offline Media")
                }

                item(key = "customization_nav_card") {
                    NexagramCard {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SettingsNavRow(
                                icon = Icons.Filled.Palette,
                                title = "Appearance & Customization",
                                subtitle = "${prefs.effectiveThemeMode(uiState.activeSlotId).label} · ${prefs.fontProfile.displayName} · ${prefs.chatBackgroundPreset.label}",
                                onClick = onNavigateToAppearance,
                                testTag = "settings_nav_appearance",
                            )
                            HorizontalDivider(color = ext.silverHairline, modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsNavRow(
                                icon = Icons.Filled.FolderOpen,
                                title = "Local Media & Download Manager",
                                subtitle = "Browse offline permitted photos, videos, voice notes & active transfers",
                                onClick = onNavigateToMediaManager,
                                testTag = "settings_nav_media_manager",
                            )
                            HorizontalDivider(color = ext.silverHairline, modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsNavRow(
                                icon = Icons.Filled.CloudDone,
                                title = "NEXAGRAM Cloud Sync (Firebase)",
                                subtitle = firebaseUser?.email?.let { "Connected as $it · Vault, Folders & Settings" }
                                    ?: "Sign in with Google to back up Vault, Folders & Preferences",
                                onClick = onNavigateToCloudSync,
                                testTag = "settings_nav_cloud_sync",
                            )
                        }
                    }
                }

                // NEXAGRAM Mod & Voice Controls
                item(key = "nexagram_mod_header") {
                    NexagramSectionHeader(
                        title = "NEXAGRAM Mod Controls",
                        badge = prefs.voiceEffectMode.label,
                    )
                }

                item(key = "nexagram_mod_card") {
                    NexagramCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.GraphicEq,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "Voice Effect Preset (${prefs.voiceEffectMode.label})",
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                }
                                Text(
                                    text = prefs.voiceEffectMode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(VoiceEffectMode.entries, key = { it.name }) { mode ->
                                        FilterChip(
                                            selected = prefs.voiceEffectMode == mode,
                                            onClick = { viewModel.setVoiceEffectMode(mode) },
                                            label = { Text(mode.label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                            ),
                                            modifier = Modifier.testTag("settings_voice_effect_${mode.name.lowercase()}"),
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = ext.silverHairline, modifier = Modifier.padding(horizontal = 16.dp))

                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SettingsSwitchRow(
                                    icon = Icons.Filled.AudioFile,
                                    title = "Use Device Audio",
                                    subtitle = if (prefs.selectedDeviceAudioName.isNotBlank()) {
                                        "Selected: ${prefs.selectedDeviceAudioName}"
                                    } else {
                                        "Pick a local audio track via zero-permission SAF for voice notes & call playback"
                                    },
                                    checked = prefs.useDeviceAudioEnabled,
                                    onCheckedChange = viewModel::setUseDeviceAudioEnabled,
                                    testTag = "settings_use_device_audio_switch",
                                )
                                OutlinedButton(
                                    onClick = { deviceAudioPickerLauncher.launch(arrayOf("audio/*")) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_pick_device_audio_button"),
                                ) {
                                    Icon(Icons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (prefs.selectedDeviceAudioName.isNotBlank()) {
                                            "Change Audio Track (${prefs.selectedDeviceAudioName})"
                                        } else {
                                            "Select Device Audio File"
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            HorizontalDivider(color = ext.silverHairline, modifier = Modifier.padding(horizontal = 16.dp))

                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                SettingsSwitchRow(
                                    icon = Icons.Filled.Mic,
                                    title = "Steady (Non-Blinking) Mic Indicator",
                                    subtitle = "OFF by default. Keep voice chat mic indicator steady without pulsing.",
                                    checked = prefs.nonBlinkingMicIndicator,
                                    onCheckedChange = viewModel::setNonBlinkingMicIndicator,
                                    testTag = "settings_mic_blink_switch",
                                )
                                SettingsSwitchRow(
                                    icon = Icons.Filled.DoNotDisturbOn,
                                    title = "Pause Online Status",
                                    subtitle = "Pause foreground TDLib online heartbeat while browsing.",
                                    checked = ghost.suppressOnlinePresence,
                                    onCheckedChange = viewModel::setGhostOnlineSuppressed,
                                    testTag = "settings_online_status_switch",
                                )
                                SettingsSwitchRow(
                                    icon = Icons.Filled.EditOff,
                                    title = "Suppress Typing Status",
                                    subtitle = "Do not transmit typing indicators while composing.",
                                    checked = ghost.suppressTypingIndicators,
                                    onCheckedChange = viewModel::setGhostTypingSuppressed,
                                    testTag = "settings_typing_status_switch",
                                )
                                SettingsSwitchRow(
                                    icon = Icons.Filled.MarkChatUnread,
                                    title = "Hold Private Message Reads",
                                    subtitle = "Keep private chats unread when opening.",
                                    checked = ghost.holdReadReceipts && ghost.holdPrivateReadReceipts,
                                    onCheckedChange = viewModel::setGhostHoldPrivateReads,
                                    testTag = "settings_seen_private_msg_switch",
                                )
                                SettingsSwitchRow(
                                    icon = Icons.Filled.MarkChatUnread,
                                    title = "Hold Group & Channel Reads",
                                    subtitle = "Keep groups and channels unread when opening.",
                                    checked = ghost.holdReadReceipts && (ghost.holdGroupReadReceipts || ghost.holdChannelReadReceipts),
                                    onCheckedChange = viewModel::setGhostHoldGroupChannelReads,
                                    testTag = "settings_seen_group_msg_switch",
                                )
                                SettingsSwitchRow(
                                    icon = Icons.Filled.VisibilityOff,
                                    title = "Hold Private Voice/Media Tags",
                                    subtitle = "Withhold openMessageContent receipts in private chats.",
                                    checked = ghost.holdPrivateContentReads,
                                    onCheckedChange = viewModel::setGhostHoldPrivateContentReads,
                                    testTag = "settings_seen_private_tag_switch",
                                )
                                SettingsSwitchRow(
                                    icon = Icons.Filled.VisibilityOff,
                                    title = "Hold Group/Channel Voice/Media Tags",
                                    subtitle = "Withhold openMessageContent receipts in groups & channels.",
                                    checked = ghost.holdChannelContentReads,
                                    onCheckedChange = viewModel::setGhostHoldChannelContentReads,
                                    testTag = "settings_seen_channel_tag_switch",
                                )
                                SettingsSwitchRow(
                                    icon = Icons.Filled.Visibility,
                                    title = "Mark Read Only After Reply",
                                    subtitle = "Automatically send read receipt once you reply in a held chat.",
                                    checked = ghost.markReadAfterSend,
                                    onCheckedChange = viewModel::setGhostMarkReadAfterSend,
                                    testTag = "settings_seen_on_reply_switch",
                                )
                                SettingsSwitchRow(
                                    icon = Icons.Filled.Visibility,
                                    title = "Hold Story View Receipts",
                                    subtitle = "Suppress story read receipts where TDLib permits.",
                                    checked = ghost.holdStoryReadReceipts,
                                    onCheckedChange = viewModel::setGhostHoldStoryReads,
                                    testTag = "settings_seen_stories_switch",
                                )
                            }
                        }
                    }
                }

                // Local Storage & Auto-Download Preferences
                item(key = "storage_header") {
                    NexagramSectionHeader(
                        title = stringResource(R.string.settings_storage_section),
                        badge = formatByteSize(uiState.storage.totalBytes),
                    )
                }

                item(key = "storage_card") {
                    NexagramCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconBadge(icon = Icons.Filled.Storage, contentDescription = null)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text("On-Device Footprint", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "Room Vault, DataStore, TDLib media & cache",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = viewModel::refreshStorage,
                                    modifier = Modifier.testTag("settings_refresh_storage_button"),
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh storage stats")
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                StorageStatTile("Vault DB", formatByteSize(uiState.storage.databaseBytes), Modifier.weight(1f))
                                StorageStatTile("TDLib", formatByteSize(uiState.storage.tdLibFilesBytes), Modifier.weight(1f))
                                StorageStatTile("Cache", formatByteSize(uiState.storage.cacheBytes), Modifier.weight(1f))
                            }

                            Button(
                                onClick = {
                                    viewModel.clearCache {
                                        coroutineScope.launch { snackbarHostState.showSnackbar(clearCacheSuccessMsg) }
                                    }
                                },
                                enabled = !uiState.isClearingCache,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_clear_cache_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CleaningServices,
                                    contentDescription = stringResource(R.string.cd_clear_cache),
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (uiState.isClearingCache) "Cleaning Cache…" else "Clear App Cache")
                            }

                            HorizontalDivider(color = ext.silverHairline)

                            SettingsSwitchRow(
                                icon = Icons.Filled.Wifi,
                                title = "Auto-Download on Wi-Fi Only",
                                subtitle = "Pause automatic downloads over cellular networks.",
                                checked = prefs.autoDownloadWifiOnly,
                                onCheckedChange = viewModel::setAutoDownloadWifiOnly,
                                testTag = "settings_wifi_only_switch",
                            )
                            SettingsSwitchRow(
                                icon = Icons.Filled.Image,
                                title = "Auto-Download Photos",
                                subtitle = "Automatically fetch permitted chat photos.",
                                checked = prefs.autoDownloadPhotos,
                                onCheckedChange = viewModel::setAutoDownloadPhotos,
                                testTag = "settings_auto_photos_switch",
                            )
                            SettingsSwitchRow(
                                icon = Icons.Filled.Videocam,
                                title = "Auto-Download Videos",
                                subtitle = "Off by default to keep local cache lean.",
                                checked = prefs.autoDownloadVideos,
                                onCheckedChange = viewModel::setAutoDownloadVideos,
                                testTag = "settings_auto_videos_switch",
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Cache Size Cap", style = MaterialTheme.typography.titleSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(256, 512, 1024, 2048).forEach { limitMb ->
                                        val label = if (limitMb >= 1024) "${limitMb / 1024} GB" else "$limitMb MB"
                                        FilterChip(
                                            selected = prefs.maxCacheLimitMb == limitMb,
                                            onClick = { viewModel.setMaxCacheLimitMb(limitMb) },
                                            label = { Text(label) },
                                        )
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Local Cache Retention", style = MaterialTheme.typography.titleSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(7, 30, 90, 365).forEach { days ->
                                        FilterChip(
                                            selected = prefs.mediaRetentionDays == days,
                                            onClick = { viewModel.setMediaRetentionDays(days) },
                                            label = { Text("${days}d") },
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = ext.silverHairline)

                            OutlinedButton(
                                onClick = { showDeleteAllDialog = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_delete_all_local_button"),
                            ) {
                                Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Delete All Local Data & Sessions")
                            }
                        }
                    }
                }

                // Architecture Diagnostics
                item(key = "architecture_header") {
                    NexagramSectionHeader(
                        title = stringResource(R.string.settings_architecture_section),
                        badge = "v${BuildConfig.VERSION_NAME}",
                    )
                }

                item(key = "architecture_card") {
                    NexagramCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconBadge(icon = Icons.Filled.Memory, contentDescription = null)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text("NEXAGRAM Core", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = stringResource(R.string.brand_tagline),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                StatusPill(label = "TDLib 1.8", dotColor = ext.verified)
                            }

                            HorizontalDivider(color = ext.silverHairline)

                            ArchitectureMetaRow("Application ID", uiState.readiness.applicationId)
                            ArchitectureMetaRow("Android API Level", "API ${uiState.readiness.androidApiLevel}")
                            ArchitectureMetaRow("Storage Stack", "Room 2.7 (KSP) + DataStore 1.1")
                            ArchitectureMetaRow("Telegram Engine", "Official TDLib (tdl-coroutines 18.0.0)")
                            ArchitectureMetaRow("Session Key Protection", "Android Keystore AES-256-GCM")
                        }
                    }
                }
            }
        }
    }

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = { Text("Delete All Local Data?") },
            text = {
                Text(
                    "This removes all local TDLib session directories, encryption keys, archived Vault messages, cache files, and resets all app preferences on this device."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAllDialog = false
                        viewModel.deleteAllLocalData {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("All local data and sessions erased.")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Erase Everything")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon = icon, contentDescription = null)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Open $title",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon = icon, contentDescription = null)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun StorageStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun ArchitectureMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
