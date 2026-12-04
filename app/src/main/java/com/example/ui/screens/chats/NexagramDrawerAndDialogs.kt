package com.example.ui.screens.chats

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TelegramAccountEntity
import com.example.data.telegram.TelegramDcRegistry
import com.example.data.telegram.TelegramUserSummary
import com.example.ui.components.IconBadge
import com.example.ui.components.TelegramAvatar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalNexagramColors
import com.example.ui.theme.ThemeMode

/**
 * NEXAGRAM flagship slide-out Navigation Drawer with:
 * - Royal Cobalt gradient header, avatar, Telegram ID + DC badge, and 1-tap theme cycler
 * - Expandable multi-account switcher right inside the header
 * - Inline Ghost Mode master toggle pill
 * - Direct shortcuts to Saved Messages, New Chat by @Username, Vault, Privacy, Media, Appearance, Folders, and Mod Settings
 */
@Composable
fun NexagramNavigationDrawerSheet(
    currentUser: TelegramUserSummary?,
    accounts: List<TelegramAccountEntity>,
    activeDcId: Int?,
    isAuthorized: Boolean,
    isGhostModeActive: Boolean,
    activeGhostControlCount: Int,
    effectiveThemeMode: ThemeMode,
    vaultCount: Int,
    onCycleTheme: () -> Unit,
    onToggleGhostMode: () -> Unit,
    onSwitchAccount: (Long) -> Unit,
    onAddAccount: () -> Unit,
    onSignInClick: () -> Unit,
    onOpenSavedMessages: () -> Unit,
    onOpenNewChatDialog: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenMediaManager: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenManageFolders: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCloudSync: () -> Unit = {},
) {
    val ext = LocalNexagramColors.current
    var accountsExpanded by remember { mutableStateOf(false) }

    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.width(316.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            // Royal Blue / Deep Sapphire Gradient Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(ext.royalGradientStart, ext.royalGradientEnd),
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.22f))
                                .padding(2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            TelegramAvatar(
                                title = currentUser?.displayName ?: "NEXAGRAM",
                                localFilePath = currentUser?.avatarLocalPath,
                                size = 58.dp,
                            )
                        }

                        IconButton(
                            onClick = onCycleTheme,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .testTag("drawer_cycle_theme_button"),
                        ) {
                            Icon(
                                imageVector = if (effectiveThemeMode.isDarkPalette == false) {
                                    Icons.Filled.DarkMode
                                } else {
                                    Icons.Filled.LightMode
                                },
                                contentDescription = "Switch app theme (${effectiveThemeMode.label})",
                                tint = Color.White,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { accountsExpanded = !accountsExpanded }
                            .padding(vertical = 2.dp)
                            .testTag("drawer_account_expand_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentUser?.displayName ?: "NEXAGRAM",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (currentUser != null) {
                                    listOfNotNull(
                                        currentUser.username.takeIf { it.isNotBlank() }?.let { "@$it" },
                                        "ID ${currentUser.userId}",
                                    ).joinToString(" · ")
                                } else {
                                    "Your Telegram, Your Rules."
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = Color(0xFFD6E4FF),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (isAuthorized) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color.White.copy(alpha = 0.16f),
                                ) {
                                    Text(
                                        text = TelegramDcRegistry.formatDcBadge(activeDcId),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        Icon(
                            imageVector = if (accountsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = "Toggle account list",
                            tint = Color.White,
                        )
                    }
                }
            }

            // Expandable Multi-Account List inside Drawer
            AnimatedVisibility(visible = accountsExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(vertical = 6.dp),
                ) {
                    accounts.forEach { account ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (account.isActive && !account.isSignedIn) {
                                        onSignInClick()
                                    } else {
                                        onSwitchAccount(account.slotId)
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TelegramAvatar(
                                title = account.displayName.ifBlank { "Slot ${account.slotId}" },
                                localFilePath = account.avatarLocalPath,
                                size = 34.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = account.displayName.ifBlank { "Account Slot #${account.slotId}" },
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (account.isSignedIn) {
                                        account.username.takeIf { it.isNotBlank() }?.let { "@$it" }
                                            ?: account.maskedPhone.ifBlank { "Active Session" }
                                    } else {
                                        "Tap to sign in"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (account.isActive) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(ext.verified),
                                )
                            }
                        }
                    }
                    DrawerActionRow(
                        icon = Icons.Filled.PersonAdd,
                        title = "Add Telegram Account",
                        subtitle = null,
                        onClick = onAddAccount,
                        testTag = "drawer_add_account",
                    )
                    HorizontalDivider(color = ext.silverHairline)
                }
            }

            // Quick Ghost Mode Toggle Strip
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isGhostModeActive) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(
                    1.dp,
                    if (isGhostModeActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else ext.silverHairline,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onToggleGhostMode)
                    .testTag("drawer_ghost_mode_card"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconBadge(
                        icon = if (isGhostModeActive) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = null,
                        tint = if (isGhostModeActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                        containerColor = if (isGhostModeActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ghost Mode",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = if (isGhostModeActive) "$activeGhostControlCount stealth rule(s) active" else "Tap to hold receipts & presence",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = isGhostModeActive,
                        onCheckedChange = { onToggleGhostMode() },
                    )
                }
            }

            if (isAuthorized) {
                DrawerActionRow(
                    icon = Icons.Filled.Bookmark,
                    title = "Saved Messages",
                    subtitle = "Your personal Telegram cloud notes",
                    onClick = onOpenSavedMessages,
                    testTag = "drawer_saved_messages",
                )
                DrawerActionRow(
                    icon = Icons.Filled.AlternateEmail,
                    title = "New Chat by @Username",
                    subtitle = "Start a chat or join a public channel",
                    onClick = onOpenNewChatDialog,
                    testTag = "drawer_new_chat",
                )
            } else {
                DrawerActionRow(
                    icon = Icons.AutoMirrored.Filled.Login,
                    title = "Sign In with Telegram",
                    subtitle = "Connect real TDLib MTProto session",
                    onClick = onSignInClick,
                    testTag = "drawer_sign_in",
                )
            }

            HorizontalDivider(color = ext.silverHairline, modifier = Modifier.padding(vertical = 6.dp))

            DrawerActionRow(
                icon = Icons.Filled.Lock,
                title = "Message & Evidence Vault",
                subtitle = "$vaultCount locally archived record(s)",
                onClick = onOpenVault,
                testTag = "drawer_vault",
            )
            DrawerActionRow(
                icon = Icons.Filled.Shield,
                title = "Ghost & Privacy Suite",
                subtitle = "Read receipts, app lock & screen shield",
                onClick = onOpenPrivacy,
                testTag = "drawer_privacy",
            )
            DrawerActionRow(
                icon = Icons.Filled.Download,
                title = "Downloads & Offline Media",
                subtitle = "Queue, cache & SAF export",
                onClick = onOpenMediaManager,
                testTag = "drawer_media_manager",
            )
            DrawerActionRow(
                icon = Icons.Filled.ColorLens,
                title = "Appearance & Wallpapers",
                subtitle = "Theme: ${effectiveThemeMode.label}",
                onClick = onOpenAppearance,
                testTag = "drawer_appearance",
            )
            DrawerActionRow(
                icon = Icons.Filled.FolderOpen,
                title = "Chat Folders",
                subtitle = "Organize custom conversation tabs",
                onClick = onOpenManageFolders,
                testTag = "drawer_folders",
            )
            DrawerActionRow(
                icon = Icons.Filled.CloudDone,
                title = "NEXAGRAM Cloud Sync",
                subtitle = "Google Sign-In · Firebase backup & restore",
                onClick = onOpenCloudSync,
                testTag = "drawer_cloud_sync",
            )
            DrawerActionRow(
                icon = Icons.Filled.Settings,
                title = "Mod Controls & Settings",
                subtitle = "Voice effects, device audio & TDLib",
                onClick = onOpenSettings,
                testTag = "drawer_settings",
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DrawerActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun NewChatByUsernameDialog(
    onDismiss: () -> Unit,
    onSearchAndOpen: (String) -> Unit,
    onOpenSavedMessages: () -> Unit,
) {
    var username by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start New Conversation") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Enter any Telegram @username, bot, group, or public channel handle to open it live via TDLib.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Telegram @username") },
                    placeholder = { Text("@telegram") },
                    leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_chat_username_input"),
                )
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenSavedMessages()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_chat_saved_messages_button"),
                ) {
                    Icon(Icons.Filled.Bookmark, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Saved Messages")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (username.trim().removePrefix("@").length >= 3) {
                        onSearchAndOpen(username)
                        onDismiss()
                    }
                },
                enabled = username.trim().removePrefix("@").length >= 3,
                modifier = Modifier.testTag("new_chat_open_button"),
            ) {
                Text("Open Chat")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
