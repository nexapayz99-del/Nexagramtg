package com.example.data.telegram

/**
 * Official Telegram Data Center (DC1–DC5) lookup for NEXAGRAM peer metadata.
 */
object TelegramDcRegistry {
    fun dcLocationName(dcId: Int): String = when (dcId) {
        1, 3 -> "Miami FL, USA"
        2, 4 -> "Amsterdam, NL"
        5 -> "Singapore, SG"
        else -> "Telegram Cloud"
    }

    fun formatDcBadge(dcId: Int?): String =
        if (dcId != null && dcId in 1..5) {
            "DC$dcId · ${dcLocationName(dcId)}"
        } else {
            "MTProto Cloud · TDLib"
        }
}

/**
 * Detailed Telegram chat / peer metadata fetched live via TDLib for the NEXAGRAM Chat Info sheet.
 */
data class TelegramChatInfo(
    val chatId: Long,
    val peerId: Long?,
    val title: String,
    val kind: TelegramChatKind,
    val username: String,
    val phoneNumber: String,
    val bioOrDescription: String,
    val memberCount: Int?,
    val dcId: Int?,
    val hasProtectedContent: Boolean,
    val isPinned: Boolean,
    val isMuted: Boolean,
    val avatarLocalPath: String?,
) {
    val dcDisplayLabel: String
        get() = TelegramDcRegistry.formatDcBadge(dcId)
}
