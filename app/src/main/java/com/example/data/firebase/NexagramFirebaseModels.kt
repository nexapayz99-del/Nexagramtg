package com.example.data.firebase

import androidx.annotation.Keep
import com.example.data.local.FolderFilterType
import com.example.data.local.VaultCategory
import com.example.data.local.VaultSourceType
import com.example.data.preferences.ChatBackgroundPreset
import com.example.data.preferences.ChatBubbleStyle
import com.example.data.preferences.ChatListDensity
import com.example.data.preferences.NavigationAppearance
import com.example.data.preferences.VoiceEffectMode
import com.example.ui.theme.FontProfile
import com.example.ui.theme.FontSizeScale
import com.example.ui.theme.ThemeMode
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudVaultItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val senderName: String = "",
    val senderHandle: String = "",
    val senderTelegramId: String = "",
    val chatTitle: String = "",
    val messageBody: String = "",
    val originalTimestampMillis: Long = 0L,
    val category: String = VaultCategory.GENERAL.name,
    val sourceType: String = VaultSourceType.MANUAL_CAPTURE.name,
    val evidenceNotes: String = "",
    val contentHashSha256: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun safeCategoryEnum(): VaultCategory =
        VaultCategory.entries.firstOrNull { it.name == category } ?: VaultCategory.GENERAL

    fun safeSourceTypeEnum(): VaultSourceType =
        VaultSourceType.entries.firstOrNull { it.name == sourceType } ?: VaultSourceType.MANUAL_CAPTURE
}

@Keep
@IgnoreExtraProperties
data class CloudChatFolder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val filterType: String = FolderFilterType.CUSTOM.name,
    val sortOrder: Long = 0L,
    val systemDefault: Boolean = false,
    val includeMuted: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun safeFilterTypeEnum(): FolderFilterType =
        FolderFilterType.entries.firstOrNull { it.name == filterType } ?: FolderFilterType.CUSTOM
}

@Keep
@IgnoreExtraProperties
data class CloudPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val themeMode: String = ThemeMode.SYSTEM.name,
    val fontProfile: String = FontProfile.ROYAL_OUTFIT.name,
    val fontSizeScale: String = FontSizeScale.STANDARD.name,
    val chatBubbleStyle: String = ChatBubbleStyle.MODERN.name,
    val chatBackgroundPreset: String = ChatBackgroundPreset.ROYAL_CLEAN.name,
    val chatListDensity: String = ChatListDensity.STANDARD.name,
    val navigationAppearance: String = NavigationAppearance.LABELED.name,
    val voiceEffectMode: String = VoiceEffectMode.NORMAL.name,
    val ghostHoldReadReceipts: Boolean = false,
    val ghostSuppressTyping: Boolean = false,
    val ghostSuppressOnline: Boolean = false,
    val ghostAutoArchiveBeforeDelete: Boolean = false,
    val screenSecurityEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun safeThemeMode(): ThemeMode =
        ThemeMode.entries.firstOrNull { it.name == themeMode } ?: ThemeMode.SYSTEM

    fun safeFontProfile(): FontProfile =
        FontProfile.entries.firstOrNull { it.name == fontProfile } ?: FontProfile.ROYAL_OUTFIT

    fun safeFontSizeScale(): FontSizeScale =
        FontSizeScale.entries.firstOrNull { it.name == fontSizeScale } ?: FontSizeScale.STANDARD

    fun safeChatBubbleStyle(): ChatBubbleStyle =
        ChatBubbleStyle.entries.firstOrNull { it.name == chatBubbleStyle } ?: ChatBubbleStyle.MODERN

    fun safeChatBackgroundPreset(): ChatBackgroundPreset =
        ChatBackgroundPreset.entries.firstOrNull { it.name == chatBackgroundPreset } ?: ChatBackgroundPreset.ROYAL_CLEAN

    fun safeChatListDensity(): ChatListDensity =
        ChatListDensity.entries.firstOrNull { it.name == chatListDensity } ?: ChatListDensity.STANDARD

    fun safeNavigationAppearance(): NavigationAppearance =
        NavigationAppearance.entries.firstOrNull { it.name == navigationAppearance } ?: NavigationAppearance.LABELED

    fun safeVoiceEffectMode(): VoiceEffectMode =
        VoiceEffectMode.entries.firstOrNull { it.name == voiceEffectMode } ?: VoiceEffectMode.NORMAL
}

object FirestoreIdSanitizer {
    private val safeCharsRegex = Regex("[^a-zA-Z0-9_\\-]")

    fun buildVaultDocId(contentHashSha256: String): String {
        val cleaned = safeCharsRegex.replace(contentHashSha256, "").take(32)
        return if (cleaned.isNotEmpty()) "vault_$cleaned" else "vault_item"
    }

    fun buildFolderDocId(name: String, filterType: String): String {
        val raw = "${filterType.lowercase()}_${name.trim().lowercase()}"
        val cleaned = safeCharsRegex.replace(raw, "_").replace(Regex("_+"), "_").trim('_').take(48)
        return if (cleaned.isNotEmpty()) "folder_$cleaned" else "folder_custom"
    }
}
