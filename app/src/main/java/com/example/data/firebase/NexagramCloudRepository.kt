package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.local.ChatFolderEntity
import com.example.data.local.FolderFilterType
import com.example.data.local.VaultCategory
import com.example.data.local.VaultMessageEntity
import com.example.data.local.VaultSourceType
import com.example.data.preferences.NexagramPreferences
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class NexagramCloudRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUserId != null) {
            check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user Firestore operation." }
        }
        return uid
    }

    // --- Real-Time Observation Flows (First-Party .snapshots() + ServerTimestampBehavior.ESTIMATE) ---

    fun observeUserProfile(userId: String): Flow<CloudUserProfile?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(CloudUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeVaultItems(userId: String): Flow<List<CloudVaultItem>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/vaultItems"
        emitAll(
            db.collection("users").document(uid).collection("vaultItems")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudVaultItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.originalTimestampMillis }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeChatFolders(userId: String): Flow<List<CloudChatFolder>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/chatFolders"
        emitAll(
            db.collection("users").document(uid).collection("chatFolders")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudChatFolder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedBy { it.sortOrder }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCloudPreferences(userId: String): Flow<CloudPreferences?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/settings/preferences"
        emitAll(
            db.collection("users").document(uid).collection("settings").document("preferences")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(CloudPreferences::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    // --- Authenticated Write Mutations (Result<Unit> + Server Timestamps + Rule-Parity Validation) ---

    suspend fun ensureUserProfile(
        userId: String,
        displayName: String,
        email: String?,
        photoUrl: String?,
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val safeName = displayName.trim().ifBlank { "Nexagram User" }.take(80)
            val safeEmail = email?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            val safePhoto = photoUrl?.trim()?.take(500)?.takeIf { it.isNotEmpty() }

            val docRef = db.collection("users").document(uid)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (safeEmail != null) updates["email"] = safeEmail
                if (safePhoto != null) updates["photoUrl"] = safePhoto
                docRef.update(updates).await()
            } else {
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to safePhoto,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun syncVaultItem(userId: String, entry: VaultMessageEntity): Result<Unit> {
        val docId = FirestoreIdSanitizer.buildVaultDocId(entry.contentHashSha256)
        val path = "users/$userId/vaultItems/$docId"
        return try {
            val uid = requireUserId(userId)
            val safeSender = entry.senderName.trim().ifBlank { "Unknown Sender" }.take(120)
            val safeHandle = entry.senderHandle.trim().take(80)
            val safeTelegramId = entry.senderTelegramId.trim().take(64)
            val safeChat = entry.chatTitle.trim().ifBlank { safeSender }.take(150)
            val safeBody = entry.messageBody.trim().ifBlank { "(empty)" }.take(8000)
            val safeNotes = entry.evidenceNotes.trim().take(2000)
            val safeHash = entry.contentHashSha256.trim().ifBlank { docId }.take(128)
            val safeCategory = VaultCategory.entries.firstOrNull { it.name == entry.category }?.name
                ?: VaultCategory.GENERAL.name
            val safeSource = VaultSourceType.entries.firstOrNull { it.name == entry.sourceType }?.name
                ?: VaultSourceType.MANUAL_CAPTURE.name
            val safeOriginalTs = entry.originalTimestampMillis.coerceIn(0L, 9_999_999_999_999L)

            val docRef = db.collection("users").document(uid).collection("vaultItems").document(docId)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "evidenceNotes" to safeNotes,
                        "category" to safeCategory,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "senderName" to safeSender,
                    "senderHandle" to safeHandle,
                    "senderTelegramId" to safeTelegramId,
                    "chatTitle" to safeChat,
                    "messageBody" to safeBody,
                    "originalTimestampMillis" to safeOriginalTs,
                    "category" to safeCategory,
                    "sourceType" to safeSource,
                    "evidenceNotes" to safeNotes,
                    "contentHashSha256" to safeHash,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudVaultItem(userId: String, itemId: String): Result<Unit> {
        val path = "users/$userId/vaultItems/$itemId"
        return try {
            val uid = requireUserId(userId)
            require(itemId.isNotBlank()) { "Vault item ID must not be blank" }
            db.collection("users").document(uid).collection("vaultItems").document(itemId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncChatFolder(userId: String, folder: ChatFolderEntity): Result<Unit> {
        val docId = FirestoreIdSanitizer.buildFolderDocId(folder.name, folder.filterType)
        val path = "users/$userId/chatFolders/$docId"
        return try {
            val uid = requireUserId(userId)
            val safeName = folder.name.trim().ifBlank { "Folder" }.take(40)
            val safeFilter = FolderFilterType.entries.firstOrNull { it.name == folder.filterType }?.name
                ?: FolderFilterType.CUSTOM.name
            val safeOrder = folder.sortOrder.coerceIn(0, 1000)

            val docRef = db.collection("users").document(uid).collection("chatFolders").document(docId)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "name" to safeName,
                        "filterType" to safeFilter,
                        "sortOrder" to safeOrder,
                        "includeMuted" to folder.includeMuted,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "name" to safeName,
                    "filterType" to safeFilter,
                    "sortOrder" to safeOrder,
                    "systemDefault" to folder.isSystemDefault,
                    "includeMuted" to folder.includeMuted,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudChatFolder(userId: String, folderId: String): Result<Unit> {
        val path = "users/$userId/chatFolders/$folderId"
        return try {
            val uid = requireUserId(userId)
            require(folderId.isNotBlank()) { "Folder ID must not be blank" }
            db.collection("users").document(uid).collection("chatFolders").document(folderId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncPreferences(userId: String, prefs: NexagramPreferences): Result<Unit> {
        val path = "users/$userId/settings/preferences"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("settings").document("preferences")
            val existingSnap = docRef.get().await()

            val mutableFields = mapOf<String, Any>(
                "themeMode" to prefs.themeMode.name.take(40),
                "fontProfile" to prefs.fontProfile.name.take(40),
                "fontSizeScale" to prefs.fontSizeScale.name.take(40),
                "chatBubbleStyle" to prefs.chatBubbleStyle.name.take(40),
                "chatBackgroundPreset" to prefs.chatBackgroundPreset.name.take(40),
                "chatListDensity" to prefs.chatListDensity.name.take(40),
                "navigationAppearance" to prefs.navigationAppearance.name.take(40),
                "voiceEffectMode" to prefs.voiceEffectMode.name.take(40),
                "ghostHoldReadReceipts" to prefs.ghostMode.holdReadReceipts,
                "ghostSuppressTyping" to prefs.ghostMode.suppressTypingIndicators,
                "ghostSuppressOnline" to prefs.ghostMode.suppressOnlinePresence,
                "ghostAutoArchiveBeforeDelete" to prefs.ghostMode.autoArchiveBeforeDelete,
                "screenSecurityEnabled" to prefs.screenSecurityEnabled,
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            if (existingSnap.exists()) {
                docRef.update(mutableFields).await()
            } else {
                val createPayload = mutableFields + mapOf(
                    "userId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
