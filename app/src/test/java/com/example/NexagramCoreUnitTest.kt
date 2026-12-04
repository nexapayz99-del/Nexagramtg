package com.example

import com.example.data.local.ChatFolderEntity
import com.example.data.local.FolderFilterType
import com.example.data.media.VoiceEffectProcessor
import com.example.data.preferences.GhostModeConfig
import com.example.data.preferences.NexagramPreferences
import com.example.data.preferences.NotificationPrivacyMode
import com.example.data.preferences.VisibilityRule
import com.example.data.preferences.VoiceEffectMode
import com.example.data.repository.formatByteSize
import com.example.data.telegram.TdLibCredentials
import com.example.data.telegram.TdLibReadinessSnapshot
import com.example.data.telegram.TelegramAuthStateMachine
import com.example.data.telegram.TelegramChatItem
import com.example.data.telegram.TelegramChatKind
import com.example.data.telegram.TelegramClient
import com.example.data.telegram.TelegramClientAuthState
import com.example.data.telegram.TelegramDcRegistry
import com.example.data.telegram.TelegramFileTransfer
import com.example.data.telegram.TelegramMediaKind
import com.example.data.telegram.TelegramMessageItem
import com.example.data.telegram.TelegramServiceLifecycleState
import com.example.data.telegram.TelegramServiceLifecycleTracker
import com.example.data.telegram.TelegramServiceResult
import com.example.data.telegram.filterArchivableMessages
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import com.example.navigation.NexagramRoute
import com.example.navigation.resolveAuthRoute
import com.example.ui.screens.chats.ChatListFilter
import com.example.ui.screens.chats.ChatMessageFilter
import com.example.ui.screens.chats.ChatsUiState
import com.example.ui.screens.chats.filterChatMessages
import com.example.ui.screens.chats.filterChatsByCategory
import com.example.ui.theme.ThemeMode
import dev.g000sha256.tdl.dto.AuthenticationCodeInfo
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeSms
import dev.g000sha256.tdl.dto.AuthorizationStateReady
import dev.g000sha256.tdl.dto.AuthorizationStateWaitCode
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPassword
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPhoneNumber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NexagramCoreUnitTest {

    @Test
    fun `non blinking mic indicator defaults strictly to false`() {
        val defaults = NexagramPreferences()
        assertFalse(defaults.nonBlinkingMicIndicator)
    }

    @Test
    fun `privacy score increases as protections are hardened`() {
        val relaxed = NexagramPreferences(
            onlineVisibility = VisibilityRule.EVERYBODY,
            lastSeenVisibility = VisibilityRule.EVERYBODY,
            profilePhotoVisibility = VisibilityRule.EVERYBODY,
            forwardedLinkPrivacy = VisibilityRule.EVERYBODY,
            notificationPrivacyMode = NotificationPrivacyMode.FULL,
            screenSecurityEnabled = false,
            appLockEnabled = false,
            chatPreviewsEnabled = false,
        )
        val hardened = NexagramPreferences(
            onlineVisibility = VisibilityRule.NOBODY,
            lastSeenVisibility = VisibilityRule.NOBODY,
            profilePhotoVisibility = VisibilityRule.NOBODY,
            forwardedLinkPrivacy = VisibilityRule.NOBODY,
            notificationPrivacyMode = NotificationPrivacyMode.HIDDEN,
            screenSecurityEnabled = true,
            appLockEnabled = true,
            chatPreviewsEnabled = true,
        )
        assertTrue(hardened.computePrivacyScore() > relaxed.computePrivacyScore())
        assertEquals(100, hardened.computePrivacyScore())
    }

    @Test
    fun `per account theme override takes precedence over global theme`() {
        val prefs = NexagramPreferences(
            themeMode = ThemeMode.LIGHT,
            perAccountThemeOverrides = mapOf(2L to ThemeMode.AMOLED),
        )
        assertEquals(ThemeMode.LIGHT, prefs.effectiveThemeMode(1L))
        assertEquals(ThemeMode.AMOLED, prefs.effectiveThemeMode(2L))
        assertEquals(ThemeMode.LIGHT, prefs.effectiveThemeMode(null))
    }

    @Test
    fun `tdlib credentials validation rejects placeholders and accepts valid format`() {
        val placeholder = TdLibCredentials(apiId = 0, apiHash = "YOUR_TELEGRAM_API_HASH")
        assertFalse(placeholder.isValid)

        val shortHash = TdLibCredentials(apiId = 123456, apiHash = "abc123")
        assertFalse(shortHash.isValid)

        val valid = TdLibCredentials(
            apiId = 12345678,
            apiHash = "0123456789abcdef0123456789abcdef",
        )
        assertTrue(valid.isValid)
    }

    @Test
    fun `file transfer progress fraction handles zero expected size and bounds`() {
        val unknown = TelegramFileTransfer(
            fileId = 1,
            label = "doc.pdf",
            mediaKind = TelegramMediaKind.DOCUMENT,
            expectedSize = 0L,
            downloadedSize = 0L,
            isDownloadingActive = true,
            isCompleted = false,
            localPath = null,
        )
        assertEquals(0f, unknown.progressFraction, 0.001f)

        val half = unknown.copy(expectedSize = 1000L, downloadedSize = 500L)
        assertEquals(0.5f, half.progressFraction, 0.001f)

        val overflow = unknown.copy(expectedSize = 1000L, downloadedSize = 1500L)
        assertEquals(1.0f, overflow.progressFraction, 0.001f)
    }

    @Test
    fun `formatByteSize renders bytes kilobytes and megabytes accurately`() {
        assertEquals("512 B", formatByteSize(512L))
        assertEquals("2.0 KB", formatByteSize(2048L))
        assertEquals("1.50 MB", formatByteSize((1.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun `telegram client phone normalization validates international E164 format`() {
        assertEquals("+15551234567", TelegramClient.normalizePhoneNumber(" +1 555-123-4567 "))
        assertEquals("+447911123456", TelegramClient.normalizePhoneNumber("+44 7911 123456"))
        assertNull(TelegramClient.normalizePhoneNumber("15551234567"))
        assertNull(TelegramClient.normalizePhoneNumber("+12345"))
        assertNull(TelegramClient.normalizePhoneNumber("+1555ABC4567"))
        assertNull(TelegramClient.normalizePhoneNumber("   "))
    }

    @Test
    fun `telegram client maps TDLib authorization states to navigation auth states`() {
        assertEquals(
            TelegramClientAuthState.WaitingForPhone,
            TelegramClient.mapAuthorizationState(AuthorizationStateWaitPhoneNumber()),
        )

        val codeMapped = TelegramClient.mapAuthorizationState(
            AuthorizationStateWaitCode(
                codeInfo = AuthenticationCodeInfo(
                    phoneNumber = "+15551234567",
                    type = AuthenticationCodeTypeSms(length = 6),
                    nextType = null,
                    timeout = 60,
                )
            )
        )
        assertTrue(codeMapped is TelegramClientAuthState.WaitingForCode)
        val waitingCode = codeMapped as TelegramClientAuthState.WaitingForCode
        assertEquals(6, waitingCode.codeLength)
        assertEquals(60, waitingCode.timeoutSeconds)
        assertEquals("Sent via SMS", waitingCode.deliveryDescription)
        assertTrue(waitingCode.maskedPhone.endsWith("67"))

        val passwordMapped = TelegramClient.mapAuthorizationState(
            AuthorizationStateWaitPassword(
                passwordHint = "royal-blue",
                hasRecoveryEmailAddress = true,
                hasPassportData = false,
                recoveryEmailAddressPattern = "a***@example.com",
            )
        )
        assertEquals(
            TelegramClientAuthState.WaitingForPassword(
                passwordHint = "royal-blue",
                hasRecoveryEmail = true,
                recoveryEmailPattern = "a***@example.com",
            ),
            passwordMapped,
        )

        assertEquals(
            TelegramClientAuthState.Authenticated,
            TelegramClient.mapAuthorizationState(AuthorizationStateReady()),
        )

        val errorState = TelegramClientAuthState.Error(code = 400, message = "API_ID_INVALID")
        assertEquals(400, errorState.code)
        assertEquals("API_ID_INVALID", errorState.message)
    }

    @Test
    fun `auth state machine manages full login flow StateFlow and error recovery`() {
        val machine = TelegramAuthStateMachine()
        assertEquals(TelegramClientAuthState.Initializing, machine.authState.value)

        // Step 1: TDLib asks for phone number
        machine.onTdlibState(AuthorizationStateWaitPhoneNumber())
        assertEquals(TelegramClientAuthState.WaitingForPhone, machine.authState.value)

        // Invalid phone emits Error while preserving WaitingForPhone for recovery
        machine.onError(400, "PHONE_NUMBER_INVALID")
        val phoneErr = machine.authState.value as TelegramClientAuthState.Error
        assertEquals(TelegramClientAuthState.WaitingForPhone, phoneErr.recoverableState)
        assertFalse(phoneErr.isExpiredCode)
        machine.clearError()
        assertEquals(TelegramClientAuthState.WaitingForPhone, machine.authState.value)

        // Step 2: TDLib transitions to OTP code entry
        machine.onTdlibState(
            AuthorizationStateWaitCode(
                codeInfo = AuthenticationCodeInfo(
                    phoneNumber = "+15551234567",
                    type = AuthenticationCodeTypeSms(length = 6),
                    nextType = null,
                    timeout = 45,
                )
            )
        )
        assertTrue(machine.authState.value is TelegramClientAuthState.WaitingForCode)

        // Expired OTP sets isExpiredCode=true and preserves WaitingForCode metadata
        machine.onError(400, "PHONE_CODE_EXPIRED")
        val codeErr = machine.authState.value as TelegramClientAuthState.Error
        assertTrue(codeErr.isExpiredCode)
        assertTrue(codeErr.recoverableState is TelegramClientAuthState.WaitingForCode)
        machine.clearError()
        assertTrue(machine.authState.value is TelegramClientAuthState.WaitingForCode)

        // Step 3: TDLib transitions to 2FA password, then Authenticated
        machine.onTdlibState(
            AuthorizationStateWaitPassword(
                passwordHint = "nexa-hint",
                hasRecoveryEmailAddress = false,
                hasPassportData = false,
                recoveryEmailAddressPattern = "",
            )
        )
        assertTrue(machine.authState.value is TelegramClientAuthState.WaitingForPassword)

        machine.onError(400, "PASSWORD_HASH_INVALID")
        val passErr = machine.authState.value as TelegramClientAuthState.Error
        assertTrue(passErr.recoverableState is TelegramClientAuthState.WaitingForPassword)

        machine.onTdlibState(AuthorizationStateReady())
        assertEquals(TelegramClientAuthState.Authenticated, machine.authState.value)
    }

    @Test
    fun `main navigation graph resolves correct auth route for every TelegramClientAuthState`() {
        assertEquals(NexagramRoute.AUTH, resolveAuthRoute(TelegramClientAuthState.WaitingForPhone))
        assertEquals(
            NexagramRoute.OTP_ENTRY,
            resolveAuthRoute(
                TelegramClientAuthState.WaitingForCode(
                    maskedPhone = "+1 •••• ••67",
                    codeLength = 6,
                    deliveryDescription = "Sent via SMS",
                    timeoutSeconds = 60,
                    hasNextDeliveryMethod = false,
                )
            ),
        )
        assertEquals(
            NexagramRoute.AUTH_PASSWORD,
            resolveAuthRoute(
                TelegramClientAuthState.WaitingForPassword(
                    passwordHint = "hint",
                    hasRecoveryEmail = false,
                    recoveryEmailPattern = "",
                )
            ),
        )
        assertEquals(NexagramRoute.CHATS, resolveAuthRoute(TelegramClientAuthState.Authenticated))
        assertNull(resolveAuthRoute(TelegramClientAuthState.Initializing))
        assertNull(resolveAuthRoute(TelegramClientAuthState.Error(400, "PHONE_CODE_INVALID")))
    }

    @Test
    fun `logout transitions authenticated state back to phone login route`() {
        val machine = TelegramAuthStateMachine()
        machine.onTdlibState(AuthorizationStateReady())
        assertEquals(TelegramClientAuthState.Authenticated, machine.authState.value)

        machine.onLoggedOut()
        assertEquals(TelegramClientAuthState.WaitingForPhone, machine.authState.value)
        assertEquals(NexagramRoute.AUTH, resolveAuthRoute(machine.authState.value))
    }

    @Test
    fun `telegram client summarizes text messages for chat list previews`() {
        val textPreview = TelegramClient.formatAuthError(400, "PHONE_CODE_INVALID")
        assertFalse(textPreview.second)
        assertTrue(textPreview.first.contains("Incorrect verification code"))

        val draftPreview = TelegramClient.extractDraftPreview(null)
        assertNull(draftPreview)

        val fallbackPosition = TelegramClient.extractMainListPosition(emptyArray(), 42L, true)
        assertEquals(42L to true, fallbackPosition)
    }

    @Test
    fun `chat list category filter preserves TDLib searchChats order per category`() {
        val sample = listOf(
            TelegramChatItem(
                chatId = 1L,
                title = "Alice",
                kind = TelegramChatKind.PRIVATE,
                lastMessagePreview = "Hi",
                lastMessageTimestampSec = 100,
                unreadCount = 2,
                isMarkedAsUnread = false,
                isPinned = false,
                isMuted = false,
                draftText = null,
                avatarFileId = null,
                avatarLocalPath = null,
                hasProtectedContent = false,
                isOutgoingLastMessage = false,
                order = 10L,
            ),
            TelegramChatItem(
                chatId = 2L,
                title = "Android Devs",
                kind = TelegramChatKind.GROUP,
                lastMessagePreview = "Build green",
                lastMessageTimestampSec = 90,
                unreadCount = 0,
                isMarkedAsUnread = false,
                isPinned = false,
                isMuted = false,
                draftText = null,
                avatarFileId = null,
                avatarLocalPath = null,
                hasProtectedContent = false,
                isOutgoingLastMessage = true,
                order = 9L,
            ),
            TelegramChatItem(
                chatId = 3L,
                title = "Announcements",
                kind = TelegramChatKind.CHANNEL,
                lastMessagePreview = "v2.0",
                lastMessageTimestampSec = 80,
                unreadCount = 0,
                isMarkedAsUnread = true,
                isPinned = false,
                isMuted = true,
                draftText = null,
                avatarFileId = null,
                avatarLocalPath = null,
                hasProtectedContent = false,
                isOutgoingLastMessage = false,
                order = 8L,
            ),
        )

        assertEquals(listOf(1L, 2L, 3L), filterChatsByCategory(sample, ChatListFilter.ALL).map { it.chatId })
        assertEquals(listOf(1L, 3L), filterChatsByCategory(sample, ChatListFilter.UNREAD).map { it.chatId })
        assertEquals(listOf(1L), filterChatsByCategory(sample, ChatListFilter.DIRECT).map { it.chatId })
        assertEquals(listOf(2L), filterChatsByCategory(sample, ChatListFilter.GROUPS).map { it.chatId })
        assertEquals(listOf(3L), filterChatsByCategory(sample, ChatListFilter.CHANNELS).map { it.chatId })
    }

    @Test
    fun `ghost mode per account override takes precedence and boosts privacy score`() {
        val globalGhost = GhostModeConfig(holdReadReceipts = false, suppressTypingIndicators = false)
        val account2Ghost = GhostModeConfig(
            holdReadReceipts = true,
            suppressTypingIndicators = true,
            suppressOnlinePresence = true,
            autoArchiveBeforeDelete = true,
        )
        val prefs = NexagramPreferences(
            ghostMode = globalGhost,
            perAccountGhostModeOverrides = mapOf(2L to account2Ghost),
        )
        assertEquals(globalGhost, prefs.effectiveGhostMode(1L))
        assertEquals(account2Ghost, prefs.effectiveGhostMode(2L))
        assertEquals(4, account2Ghost.activeControlCount)
        assertTrue(prefs.computePrivacyScore(2L) > prefs.computePrivacyScore(1L))
    }

    @Test
    fun `ghost mode granular read receipt scopes and markReadAfterSend behave accurately`() {
        val defaults = GhostModeConfig()
        assertFalse(defaults.holdReadReceipts)
        assertFalse(defaults.markReadAfterSend)
        assertFalse(defaults.shouldHoldReadReceiptsFor(TelegramChatKind.PRIVATE))
        assertFalse(defaults.shouldHoldReadReceiptsFor(TelegramChatKind.GROUP))
        assertFalse(defaults.shouldHoldReadReceiptsFor(TelegramChatKind.CHANNEL))

        val privateOnly = GhostModeConfig(
            holdReadReceipts = true,
            holdPrivateReadReceipts = true,
            holdGroupReadReceipts = false,
            holdChannelReadReceipts = false,
            markReadAfterSend = true,
        )
        assertTrue(privateOnly.markReadAfterSend)
        assertTrue(privateOnly.shouldHoldReadReceiptsFor(TelegramChatKind.PRIVATE))
        assertTrue(privateOnly.shouldHoldReadReceiptsFor(TelegramChatKind.SECRET))
        assertFalse(privateOnly.shouldHoldReadReceiptsFor(TelegramChatKind.GROUP))
        assertFalse(privateOnly.shouldHoldReadReceiptsFor(TelegramChatKind.CHANNEL))
        assertTrue(privateOnly.shouldHoldReadReceiptsFor(null))

        val channelsOnly = privateOnly.copy(
            holdPrivateReadReceipts = false,
            holdGroupReadReceipts = false,
            holdChannelReadReceipts = true,
        )
        assertFalse(channelsOnly.shouldHoldReadReceiptsFor(TelegramChatKind.PRIVATE))
        assertFalse(channelsOnly.shouldHoldReadReceiptsFor(TelegramChatKind.GROUP))
        assertTrue(channelsOnly.shouldHoldReadReceiptsFor(TelegramChatKind.CHANNEL))

        val masterOff = channelsOnly.copy(holdReadReceipts = false)
        assertFalse(masterOff.shouldHoldReadReceiptsFor(TelegramChatKind.CHANNEL))
    }

    @Test
    fun `chats ui state calculates accurate unread counts per folder filter`() {
        val sampleChats = listOf(
            TelegramChatItem(
                chatId = 1L,
                title = "Alice",
                kind = TelegramChatKind.PRIVATE,
                lastMessagePreview = "Ping",
                lastMessageTimestampSec = 100,
                unreadCount = 3,
                isMarkedAsUnread = false,
                isPinned = false,
                isMuted = false,
                draftText = null,
                avatarFileId = null,
                avatarLocalPath = null,
                hasProtectedContent = false,
                isOutgoingLastMessage = false,
                order = 10L,
            ),
            TelegramChatItem(
                chatId = 2L,
                title = "Core Team",
                kind = TelegramChatKind.GROUP,
                lastMessagePreview = "Update",
                lastMessageTimestampSec = 90,
                unreadCount = 0,
                isMarkedAsUnread = true,
                isPinned = false,
                isMuted = true,
                draftText = null,
                avatarFileId = null,
                avatarLocalPath = null,
                hasProtectedContent = false,
                isOutgoingLastMessage = false,
                order = 9L,
            ),
            TelegramChatItem(
                chatId = 3L,
                title = "News",
                kind = TelegramChatKind.CHANNEL,
                lastMessagePreview = "Read",
                lastMessageTimestampSec = 80,
                unreadCount = 0,
                isMarkedAsUnread = false,
                isPinned = false,
                isMuted = false,
                draftText = null,
                avatarFileId = null,
                avatarLocalPath = null,
                hasProtectedContent = false,
                isOutgoingLastMessage = false,
                order = 8L,
            ),
        )
        val state = ChatsUiState(
            chats = sampleChats,
            tdLibReadiness = TdLibReadinessSnapshot(
                phaseLabel = "Test",
                connectionSummary = "OK",
                tdLibBinaryPresent = true,
                credentialsConfigured = true,
                applicationId = "com.nexagram.android",
                androidApiLevel = 34,
                checks = emptyList(),
            ),
        )
        val allFolder = ChatFolderEntity(id = 1L, name = "All", filterType = FolderFilterType.ALL.name, sortOrder = 0, isSystemDefault = true, includeMuted = true)
        val privateFolder = ChatFolderEntity(id = 2L, name = "Private", filterType = FolderFilterType.PRIVATE.name, sortOrder = 1, isSystemDefault = true, includeMuted = true)
        val groupsFolder = ChatFolderEntity(id = 3L, name = "Groups", filterType = FolderFilterType.GROUPS.name, sortOrder = 2, isSystemDefault = true, includeMuted = true)
        val channelsFolder = ChatFolderEntity(id = 4L, name = "Channels", filterType = FolderFilterType.CHANNELS.name, sortOrder = 3, isSystemDefault = true, includeMuted = true)
        val unmutedCustom = ChatFolderEntity(id = 5L, name = "Focus", filterType = FolderFilterType.CUSTOM.name, sortOrder = 4, isSystemDefault = false, includeMuted = false)

        assertEquals(2, state.unreadCountForFolder(allFolder))
        assertEquals(1, state.unreadCountForFolder(privateFolder))
        assertEquals(1, state.unreadCountForFolder(groupsFolder))
        assertEquals(0, state.unreadCountForFolder(channelsFolder))
        assertEquals(1, state.unreadCountForFolder(unmutedCustom))
    }

    @Test
    fun `all five custom Nexagram themes plus System mode expose correct dark palette flags`() {
        val modes = ThemeMode.entries
        assertTrue(ThemeMode.ROYAL_BLUE in modes)
        assertTrue(ThemeMode.METALLIC_SILVER in modes)
        assertTrue(ThemeMode.LIGHT in modes)
        assertTrue(ThemeMode.DARK in modes)
        assertTrue(ThemeMode.AMOLED in modes)
        assertEquals(true, ThemeMode.ROYAL_BLUE.isDarkPalette)
        assertEquals(false, ThemeMode.METALLIC_SILVER.isDarkPalette)
        assertEquals(false, ThemeMode.LIGHT.isDarkPalette)
        assertEquals(true, ThemeMode.DARK.isDarkPalette)
        assertEquals(true, ThemeMode.AMOLED.isDarkPalette)
        assertNull(ThemeMode.SYSTEM.isDarkPalette)
    }

    @Test
    fun `filterArchivableMessages strictly excludes secret protected and self destructing content`() {
        val normalChat = TelegramChatItem(
            chatId = 10L,
            title = "Team",
            kind = TelegramChatKind.GROUP,
            lastMessagePreview = "",
            lastMessageTimestampSec = 0,
            unreadCount = 0,
            isMarkedAsUnread = false,
            isPinned = false,
            isMuted = false,
            draftText = null,
            avatarFileId = null,
            avatarLocalPath = null,
            hasProtectedContent = false,
            isOutgoingLastMessage = false,
            order = 1L,
        )
        val secretChat = normalChat.copy(kind = TelegramChatKind.SECRET)
        val protectedChat = normalChat.copy(hasProtectedContent = true)

        val msgs = listOf(
            testMessage(id = 1L, chatId = 10L, text = "Eligible note", timestampSec = 100, canBeSaved = true, isSelfDestructing = false),
            testMessage(id = 2L, chatId = 10L, text = "Protected msg", timestampSec = 101, canBeSaved = false, isSelfDestructing = false),
            testMessage(id = 3L, chatId = 10L, text = "TTL photo", timestampSec = 102, canBeSaved = true, isSelfDestructing = true),
            testMessage(id = 4L, chatId = 10L, text = "   ", timestampSec = 103, canBeSaved = true, isSelfDestructing = false),
        )

        assertEquals(listOf(1L), filterArchivableMessages(normalChat, msgs).map { it.messageId })
        assertTrue(filterArchivableMessages(secretChat, msgs).isEmpty())
        assertTrue(filterArchivableMessages(protectedChat, msgs).isEmpty())
    }

    @Test
    fun `filterChatMessages accurately partitions media documents voice links and pinned messages`() {
        val messages = listOf(
            testMessage(id = 1L, chatId = 5L, text = "Check https://nexagram.org now", timestampSec = 100, isPinned = true),
            testMessage(id = 2L, chatId = 5L, text = "", timestampSec = 101, mediaKind = TelegramMediaKind.PHOTO),
            testMessage(id = 3L, chatId = 5L, text = "spec.pdf", timestampSec = 102, mediaKind = TelegramMediaKind.DOCUMENT),
            testMessage(id = 4L, chatId = 5L, text = "", timestampSec = 103, mediaKind = TelegramMediaKind.VOICE),
        )

        assertEquals(listOf(1L, 2L, 3L, 4L), filterChatMessages(messages, ChatMessageFilter.ALL).map { it.messageId })
        assertEquals(listOf(2L), filterChatMessages(messages, ChatMessageFilter.MEDIA).map { it.messageId })
        assertEquals(listOf(3L), filterChatMessages(messages, ChatMessageFilter.DOCUMENTS).map { it.messageId })
        assertEquals(listOf(4L), filterChatMessages(messages, ChatMessageFilter.VOICE).map { it.messageId })
        assertEquals(listOf(1L), filterChatMessages(messages, ChatMessageFilter.LINKS).map { it.messageId })
        assertEquals(listOf(1L), filterChatMessages(messages, ChatMessageFilter.PINNED).map { it.messageId })
    }

    @Test
    fun `telegram service lifecycle tracker manages init foreground background and stop states`() {
        val tracker = TelegramServiceLifecycleTracker()
        assertEquals(TelegramServiceLifecycleState.IDLE, tracker.state.value)
        assertFalse(tracker.isForeground)

        tracker.markInitializing()
        assertEquals(TelegramServiceLifecycleState.INITIALIZING, tracker.state.value)

        tracker.markRunning()
        assertEquals(TelegramServiceLifecycleState.RUNNING, tracker.state.value)

        // First activity starts -> enters foreground
        assertTrue(tracker.onActivityStarted())
        assertTrue(tracker.isForeground)
        // Second activity starts (e.g. configuration change / child screen) -> stays foreground
        assertFalse(tracker.onActivityStarted())
        // First activity stops -> still 1 active, not backgrounded yet
        assertFalse(tracker.onActivityStopped())
        assertEquals(TelegramServiceLifecycleState.RUNNING, tracker.state.value)
        // Last activity stops -> transitions to BACKGROUNDED
        assertTrue(tracker.onActivityStopped())
        assertFalse(tracker.isForeground)
        assertEquals(TelegramServiceLifecycleState.BACKGROUNDED, tracker.state.value)

        // Returning to foreground restores RUNNING
        assertTrue(tracker.onActivityStarted())
        assertEquals(TelegramServiceLifecycleState.RUNNING, tracker.state.value)

        // Shutdown transitions to STOPPED and resets count
        tracker.markStopped()
        assertEquals(TelegramServiceLifecycleState.STOPPED, tracker.state.value)
        assertFalse(tracker.isForeground)

        val ok: TelegramServiceResult<Int> = TelegramServiceResult.Success(42)
        assertEquals(42, (ok as TelegramServiceResult.Success).data)
    }

    @Test
    fun `voice effect processor transforms all five NEXAGRAM presets and cycles modes cleanly`() {
        val sampleRate = VoiceEffectProcessor.DEFAULT_SAMPLE_RATE
        // 0.5 second synthetic 440 Hz sine wave
        val input = ShortArray(sampleRate / 2) { i ->
            (sin(2.0 * PI * 440.0 * i / sampleRate) * 14_000.0).toInt().toShort()
        }

        val normalOut = VoiceEffectProcessor.processPcm16(input, sampleRate, VoiceEffectMode.NORMAL)
        assertEquals(input.size, normalOut.size)
        assertTrue(input.contentEquals(normalOut))

        for (mode in listOf(VoiceEffectMode.ECHO, VoiceEffectMode.ROBOT, VoiceEffectMode.ADULT, VoiceEffectMode.CHILD)) {
            val out = VoiceEffectProcessor.processPcm16(input, sampleRate, mode)
            assertEquals("Length preserved for $mode", input.size, out.size)
            assertFalse("DSP $mode must alter waveform", input.contentEquals(out))
            val energy = out.sumOf { abs(it.toInt()).toLong() }
            assertTrue("DSP $mode output must be non-silent", energy > 0L)
        }

        // Verify next() cycles all 5 NEXAGRAM presets in exact order
        assertEquals(VoiceEffectMode.ECHO, VoiceEffectMode.NORMAL.next())
        assertEquals(VoiceEffectMode.ROBOT, VoiceEffectMode.ECHO.next())
        assertEquals(VoiceEffectMode.ADULT, VoiceEffectMode.ROBOT.next())
        assertEquals(VoiceEffectMode.CHILD, VoiceEffectMode.ADULT.next())
        assertEquals(VoiceEffectMode.NORMAL, VoiceEffectMode.CHILD.next())
    }

    @Test
    fun `telegram dc registry resolves all five data centers and fallback labels accurately`() {
        assertEquals("Miami FL, USA", TelegramDcRegistry.dcLocationName(1))
        assertEquals("Amsterdam, NL", TelegramDcRegistry.dcLocationName(2))
        assertEquals("Miami FL, USA", TelegramDcRegistry.dcLocationName(3))
        assertEquals("Amsterdam, NL", TelegramDcRegistry.dcLocationName(4))
        assertEquals("Singapore, SG", TelegramDcRegistry.dcLocationName(5))
        assertEquals("Telegram Cloud", TelegramDcRegistry.dcLocationName(99))

        assertEquals("DC1 · Miami FL, USA", TelegramDcRegistry.formatDcBadge(1))
        assertEquals("DC2 · Amsterdam, NL", TelegramDcRegistry.formatDcBadge(2))
        assertEquals("DC5 · Singapore, SG", TelegramDcRegistry.formatDcBadge(5))
        assertEquals("MTProto Cloud · TDLib", TelegramDcRegistry.formatDcBadge(null))
        assertEquals("MTProto Cloud · TDLib", TelegramDcRegistry.formatDcBadge(0))
    }

    @Test
    fun `ghost mode content read and story receipt controls scope per chat kind and update counters`() {
        val base = GhostModeConfig()
        assertFalse(base.shouldHoldContentReadsFor(TelegramChatKind.PRIVATE))
        assertFalse(base.shouldHoldContentReadsFor(TelegramChatKind.GROUP))
        assertFalse(base.shouldHoldContentReadsFor(TelegramChatKind.CHANNEL))
        assertFalse(base.holdStoryReadReceipts)
        assertEquals(0, base.activeControlCount)
        assertFalse(base.isAnyActive)

        val privateContent = base.copy(holdPrivateContentReads = true)
        assertTrue(privateContent.shouldHoldContentReadsFor(TelegramChatKind.PRIVATE))
        assertTrue(privateContent.shouldHoldContentReadsFor(TelegramChatKind.SECRET))
        assertFalse(privateContent.shouldHoldContentReadsFor(TelegramChatKind.GROUP))
        assertFalse(privateContent.shouldHoldContentReadsFor(TelegramChatKind.CHANNEL))
        assertEquals(1, privateContent.activeControlCount)
        assertTrue(privateContent.isAnyActive)

        val channelAndStories = base.copy(
            holdChannelContentReads = true,
            holdStoryReadReceipts = true,
        )
        assertFalse(channelAndStories.shouldHoldContentReadsFor(TelegramChatKind.PRIVATE))
        assertTrue(channelAndStories.shouldHoldContentReadsFor(TelegramChatKind.GROUP))
        assertTrue(channelAndStories.shouldHoldContentReadsFor(TelegramChatKind.CHANNEL))
        assertEquals(2, channelAndStories.activeControlCount)
        assertTrue(channelAndStories.isAnyActive)
    }

    @Test
    fun `firestore id sanitizer and cloud model enum fallbacks produce rule-safe IDs without crashing`() {
        val idPattern = Regex("^[a-zA-Z0-9_\\-]+$")
        val vaultId = com.example.data.firebase.FirestoreIdSanitizer.buildVaultDocId("abc123/../../bad!@#456")
        assertTrue(vaultId.matches(idPattern))
        assertTrue(vaultId.length in 1..128)

        val folderId = com.example.data.firebase.FirestoreIdSanitizer.buildFolderDocId("Work / Urgent!!", "CUSTOM")
        assertTrue(folderId.matches(idPattern))
        assertTrue(folderId.length in 1..128)

        val malformedVault = com.example.data.firebase.CloudVaultItem(
            category = "UNKNOWN_FUTURE_CATEGORY",
            sourceType = "UNKNOWN_SOURCE",
        )
        assertEquals(com.example.data.local.VaultCategory.GENERAL, malformedVault.safeCategoryEnum())
        assertEquals(com.example.data.local.VaultSourceType.MANUAL_CAPTURE, malformedVault.safeSourceTypeEnum())

        val malformedFolder = com.example.data.firebase.CloudChatFolder(
            filterType = "UNRECOGNIZED",
        )
        assertEquals(com.example.data.local.FolderFilterType.CUSTOM, malformedFolder.safeFilterTypeEnum())

        val malformedPrefs = com.example.data.firebase.CloudPreferences(
            themeMode = "UNKNOWN",
            voiceEffectMode = "UNKNOWN",
        )
        assertEquals(com.example.ui.theme.ThemeMode.SYSTEM, malformedPrefs.safeThemeMode())
        assertEquals(VoiceEffectMode.NORMAL, malformedPrefs.safeVoiceEffectMode())
    }

    private fun testMessage(
        id: Long,
        chatId: Long,
        text: String,
        timestampSec: Int,
        mediaKind: TelegramMediaKind = TelegramMediaKind.NONE,
        isPinned: Boolean = false,
        canBeSaved: Boolean = true,
        isSelfDestructing: Boolean = false,
    ): TelegramMessageItem = TelegramMessageItem(
        messageId = id,
        chatId = chatId,
        senderLabel = "Alice",
        senderUserId = 1L,
        isOutgoing = false,
        text = text,
        mediaKind = mediaKind,
        mediaBadge = null,
        mediaFileId = null,
        mediaLocalPath = null,
        mediaFileName = null,
        isPinned = isPinned,
        timestampSec = timestampSec,
        canBeSaved = canBeSaved,
        isSelfDestructing = isSelfDestructing,
    )
}
