package com.example.ui.screens.cloud

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.CloudChatFolder
import com.example.data.firebase.CloudPreferences
import com.example.data.firebase.CloudUserProfile
import com.example.data.firebase.CloudVaultItem
import com.example.data.firebase.NexagramCloudRepository
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.ChatFolderRepository
import com.example.data.repository.VaultRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudStreamState<out T> {
    data object Loading : CloudStreamState<Nothing>
    data class Success<T>(val data: T) : CloudStreamState<T>
    data class Error(val message: String) : CloudStreamState<Nothing>
}

data class CloudSyncSnapshot(
    val profile: CloudUserProfile?,
    val vaultItems: List<CloudVaultItem>,
    val chatFolders: List<CloudChatFolder>,
    val cloudPreferences: CloudPreferences?,
    val localVaultCount: Int,
    val localFolderCount: Int,
)

class CloudSyncViewModel(
    private val cloudRepository: NexagramCloudRepository,
    private val vaultRepository: VaultRepository,
    private val chatFolderRepository: ChatFolderRepository,
    private val preferencesRepository: PreferencesRepository,
    private val currentUserId: String,
    initialDisplayName: String,
    initialEmail: String?,
    initialPhotoUrl: String?,
) : ViewModel() {

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val cloudCombinedFlow = combine(
        cloudRepository.observeUserProfile(currentUserId),
        cloudRepository.observeVaultItems(currentUserId),
        cloudRepository.observeChatFolders(currentUserId),
        cloudRepository.observeCloudPreferences(currentUserId),
        vaultRepository.allEntries,
        chatFolderRepository.folders,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        CloudSyncSnapshot(
            profile = values[0] as CloudUserProfile?,
            vaultItems = values[1] as List<CloudVaultItem>,
            chatFolders = values[2] as List<CloudChatFolder>,
            cloudPreferences = values[3] as CloudPreferences?,
            localVaultCount = (values[4] as List<*>).size,
            localFolderCount = (values[5] as List<*>).size,
        )
    }

    val cloudState: StateFlow<CloudStreamState<CloudSyncSnapshot>> = cloudCombinedFlow
        .map<CloudSyncSnapshot, CloudStreamState<CloudSyncSnapshot>> { CloudStreamState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing NEXAGRAM Cloud Sync state", rootError)
            emit(CloudStreamState.Error(rootError.message ?: "Failed to sync with Firebase Firestore"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = CloudStreamState.Loading,
        )

    init {
        viewModelScope.launch {
            cloudRepository.ensureUserProfile(
                userId = currentUserId,
                displayName = initialDisplayName,
                email = initialEmail,
                photoUrl = initialPhotoUrl,
            )
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun backupAllToCloud() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val localPrefs = preferencesRepository.preferencesFlow.first()
                val localVault = vaultRepository.allEntries.first()
                val localFolders = chatFolderRepository.folders.first()

                var failureCount = 0
                if (cloudRepository.syncPreferences(currentUserId, localPrefs).isFailure) {
                    failureCount++
                }
                localVault.forEach { entry ->
                    if (cloudRepository.syncVaultItem(currentUserId, entry).isFailure) {
                        failureCount++
                    }
                }
                localFolders.forEach { folder ->
                    if (cloudRepository.syncChatFolder(currentUserId, folder).isFailure) {
                        failureCount++
                    }
                }

                _statusMessage.value = if (failureCount == 0) {
                    "Backed up ${localVault.size} vault record(s), ${localFolders.size} folder(s), and preferences to Firebase."
                } else {
                    "Backup finished with $failureCount error(s). Check your connection and try again."
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun restorePreferencesFromCloud() {
        val cloudPrefs = (cloudState.value as? CloudStreamState.Success)?.data?.cloudPreferences
        if (cloudPrefs == null) {
            _statusMessage.value = "No cloud preferences backup found yet."
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val current = preferencesRepository.preferencesFlow.first()
                preferencesRepository.setThemeMode(cloudPrefs.safeThemeMode())
                preferencesRepository.setFontProfile(cloudPrefs.safeFontProfile())
                preferencesRepository.setFontSizeScale(cloudPrefs.safeFontSizeScale())
                preferencesRepository.setChatBubbleStyle(cloudPrefs.safeChatBubbleStyle())
                preferencesRepository.setChatBackgroundPreset(cloudPrefs.safeChatBackgroundPreset())
                preferencesRepository.setChatListDensity(cloudPrefs.safeChatListDensity())
                preferencesRepository.setNavigationAppearance(cloudPrefs.safeNavigationAppearance())
                preferencesRepository.setVoiceEffectMode(cloudPrefs.safeVoiceEffectMode())
                preferencesRepository.setScreenSecurityEnabled(cloudPrefs.screenSecurityEnabled)
                preferencesRepository.setGhostModeConfig(
                    current.ghostMode.copy(
                        holdReadReceipts = cloudPrefs.ghostHoldReadReceipts,
                        suppressTypingIndicators = cloudPrefs.ghostSuppressTyping,
                        suppressOnlinePresence = cloudPrefs.ghostSuppressOnline,
                        autoArchiveBeforeDelete = cloudPrefs.ghostAutoArchiveBeforeDelete,
                    )
                )
                _statusMessage.value = "Restored NEXAGRAM appearance, voice preset, and Ghost Mode settings from cloud."
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun restoreVaultFromCloud() {
        val cloudItems = (cloudState.value as? CloudStreamState.Success)?.data?.vaultItems.orEmpty()
        if (cloudItems.isEmpty()) {
            _statusMessage.value = "No cloud Vault records to restore."
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val existingHashes = vaultRepository.allEntries.first()
                    .map { it.contentHashSha256 }
                    .toSet()
                var restored = 0
                cloudItems.forEach { item ->
                    if (item.contentHashSha256 !in existingHashes) {
                        vaultRepository.archiveMessage(
                            senderName = item.senderName,
                            senderHandle = item.senderHandle,
                            senderTelegramId = item.senderTelegramId,
                            chatTitle = item.chatTitle,
                            messageBody = item.messageBody,
                            category = item.safeCategoryEnum(),
                            sourceType = item.safeSourceTypeEnum(),
                            evidenceNotes = item.evidenceNotes,
                            originalTimestampMillis = item.originalTimestampMillis,
                        )
                        restored++
                    }
                }
                _statusMessage.value = if (restored > 0) {
                    "Restored $restored new Vault record(s) to this device."
                } else {
                    "All ${cloudItems.size} cloud Vault record(s) are already present locally."
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun restoreFoldersFromCloud() {
        val cloudFolders = (cloudState.value as? CloudStreamState.Success)?.data?.chatFolders.orEmpty()
        if (cloudFolders.isEmpty()) {
            _statusMessage.value = "No cloud Chat Folders to restore."
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val existingNames = chatFolderRepository.folders.first()
                    .map { it.name.trim().lowercase() }
                    .toSet()
                var restored = 0
                cloudFolders.filterNot { it.systemDefault }.forEach { folder ->
                    if (folder.name.trim().lowercase() !in existingNames) {
                        chatFolderRepository.createCustomFolder(
                            name = folder.name,
                            includeMuted = folder.includeMuted,
                        )
                        restored++
                    }
                }
                _statusMessage.value = if (restored > 0) {
                    "Restored $restored custom folder(s) from cloud."
                } else {
                    "All cloud folders are already present on this device."
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun deleteCloudVaultItem(itemId: String) {
        viewModelScope.launch {
            val result = cloudRepository.deleteCloudVaultItem(currentUserId, itemId)
            _statusMessage.value = if (result.isSuccess) {
                "Removed record from Firebase Cloud Vault."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to remove cloud Vault record."
            }
        }
    }

    fun deleteCloudFolder(folderId: String) {
        viewModelScope.launch {
            val result = cloudRepository.deleteCloudChatFolder(currentUserId, folderId)
            _statusMessage.value = if (result.isSuccess) {
                "Removed folder from Firebase Cloud Sync."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to remove cloud folder."
            }
        }
    }

    private companion object {
        const val TAG = "CloudSyncVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
