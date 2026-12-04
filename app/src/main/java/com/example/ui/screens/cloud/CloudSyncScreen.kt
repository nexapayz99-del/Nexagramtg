package com.example.ui.screens.cloud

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.AppContainer
import com.example.R
import com.example.data.firebase.NexagramCloudRepository
import com.example.data.firebase.NexagramGoogleAuthHelper
import com.example.data.firebase.authStateFlow
import com.example.ui.components.IconBadge
import com.example.ui.components.NexagramCard
import com.example.ui.components.NexagramSectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalNexagramColors
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.DateFormat
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudSyncScreen(
    appContainer: AppContainer,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    auth: FirebaseAuth = Firebase.auth,
) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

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
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("cloud_sync_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Navigate back",
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "NEXAGRAM Cloud Sync",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "Firebase Firestore · Google Sign-In",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        val user = currentUser
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (user == null) {
                // Auth-gated: No CloudSyncViewModel or Firestore listener is created while unauthenticated.
                CloudSyncAuthGate(
                    onAuthError = { msg ->
                        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp),
                )
            } else {
                // Key composition and ViewModel strictly by authenticated UID so account switches
                // or sign-outs cleanly dispose Firestore listeners.
                key(user.uid) {
                    AuthenticatedCloudSyncContent(
                        firebaseUser = user,
                        appContainer = appContainer,
                        onShowMessage = { msg ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 680.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CloudSyncAuthGate(
    onAuthError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }

    // Silent auto-sign-in attempt with GetGoogleIdOption on screen entry
    LaunchedEffect(Unit) {
        NexagramGoogleAuthHelper.attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { isLoading = false },
            onUnauthenticated = { isLoading = false },
            scope = scope,
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier,
    ) {
        item(key = "cloud_signin_hero") {
            NexagramCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        IconBadge(
                            icon = Icons.Filled.CloudQueue,
                            contentDescription = "NEXAGRAM Cloud Sync",
                            tint = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sync Your NEXAGRAM Data",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = "Sign in with Google to back up and restore your Message Vault records, custom Chat Folders, and appearance preferences across devices.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    HorizontalDivider(color = LocalNexagramColors.current.silverHairline)

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CloudFeatureBullet(
                            icon = Icons.Filled.Lock,
                            text = "Tamper-evident Message Vault archives with SHA-256 verification hashes",
                        )
                        CloudFeatureBullet(
                            icon = Icons.Filled.Folder,
                            text = "Custom Chat Folders and organization rules",
                        )
                        CloudFeatureBullet(
                            icon = Icons.Filled.Tune,
                            text = "Theme, typography, voice DSP preset, and Ghost Mode preferences",
                        )
                        CloudFeatureBullet(
                            icon = Icons.Filled.Security,
                            text = "Per-user zero-trust Firestore isolation — Telegram session keys never leave your device",
                        )
                    }

                    Button(
                        onClick = {
                            isLoading = true
                            NexagramGoogleAuthHelper.onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = { isLoading = false },
                                onAuthError = { msg ->
                                    isLoading = false
                                    onAuthError(msg)
                                },
                                scope = scope,
                                onAuthCancelled = { isLoading = false },
                            )
                        },
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("google_sign_in_button"),
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Signing in…")
                        } else {
                            Icon(
                                imageVector = Icons.Filled.CloudDone,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sign in with Google")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedCloudSyncContent(
    firebaseUser: FirebaseUser,
    appContainer: AppContainer,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val ext = LocalNexagramColors.current

    val viewModel: CloudSyncViewModel = viewModel(
        key = firebaseUser.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                CloudSyncViewModel(
                    cloudRepository = NexagramCloudRepository(db),
                    vaultRepository = appContainer.vaultRepository,
                    chatFolderRepository = appContainer.chatFolderRepository,
                    preferencesRepository = appContainer.preferencesRepository,
                    currentUserId = firebaseUser.uid,
                    initialDisplayName = firebaseUser.displayName ?: "Nexagram User",
                    initialEmail = firebaseUser.email,
                    initialPhotoUrl = firebaseUser.photoUrl?.toString(),
                )
            }
        },
    )

    val cloudState by viewModel.cloudState.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        onShowMessage(msg)
        viewModel.clearStatusMessage()
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier,
    ) {
        // Signed-in Google Cloud Account Card
        item(key = "cloud_account_card") {
            NexagramCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBadge(
                            icon = Icons.Filled.CloudDone,
                            contentDescription = "Connected to Firebase",
                            tint = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = firebaseUser.displayName?.takeIf { it.isNotBlank() } ?: "Google Account",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = firebaseUser.email ?: "UID: ${firebaseUser.uid.take(12)}…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        StatusPill(
                            label = if (isSyncing) "Syncing" else "Connected",
                            dotColor = if (isSyncing) ext.pending else ext.verified,
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Button(
                            onClick = { viewModel.backupAllToCloud() },
                            enabled = !isSyncing,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cloud_backup_now_button"),
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Backup Now")
                        }
                        OutlinedButton(
                            onClick = {
                                NexagramGoogleAuthHelper.signOut(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onSignOutComplete = { onShowMessage("Signed out of Google Cloud Sync.") },
                                )
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("google_sign_out_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }
        }

        when (val state = cloudState) {
            is CloudStreamState.Loading -> {
                item(key = "cloud_loading") {
                    NexagramCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Connecting to your Firebase Firestore workspace…",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }

            is CloudStreamState.Error -> {
                item(key = "cloud_error") {
                    NexagramCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Cloud Sync Issue",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.error,
                            )
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            is CloudStreamState.Success -> {
                val data = state.data

                item(key = "cloud_restore_header") {
                    NexagramSectionHeader(
                        title = "Restore From Firebase",
                        badge = "${data.vaultItems.size} vault · ${data.chatFolders.size} folders",
                    )
                }

                item(key = "cloud_restore_card") {
                    NexagramCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val prefsTs = data.cloudPreferences?.updatedAt ?: data.cloudPreferences?.createdAt
                            Text(
                                text = if (prefsTs != null) {
                                    "Preferences backup updated ${formatTimestamp(prefsTs)}"
                                } else {
                                    "Tap Backup Now to save your local Vault (${data.localVaultCount}), Folders (${data.localFolderCount}), and preferences to Firebase."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.restorePreferencesFromCloud() },
                                    enabled = !isSyncing && data.cloudPreferences != null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cloud_restore_prefs_button"),
                                ) {
                                    Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Settings", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.restoreVaultFromCloud() },
                                    enabled = !isSyncing && data.vaultItems.isNotEmpty(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cloud_restore_vault_button"),
                                ) {
                                    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Vault", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.restoreFoldersFromCloud() },
                                    enabled = !isSyncing && data.chatFolders.isNotEmpty(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cloud_restore_folders_button"),
                                ) {
                                    Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Folders", maxLines = 1)
                                }
                            }
                        }
                    }
                }

                if (data.vaultItems.isNotEmpty()) {
                    item(key = "cloud_vault_header") {
                        NexagramSectionHeader(
                            title = "Cloud Vault Records",
                            badge = "${data.vaultItems.size}",
                        )
                    }

                    items(data.vaultItems, key = { "cloud_vault_${it.id}" }) { item ->
                        NexagramCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = "${item.senderName} · ${item.chatTitle}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = item.messageBody,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val displayTs = item.updatedAt ?: item.createdAt ?: Timestamp.now()
                                    Text(
                                        text = "${item.safeCategoryEnum().label} · Synced ${formatTimestamp(displayTs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.deleteCloudVaultItem(item.id) },
                                    modifier = Modifier.testTag("delete_cloud_vault_${item.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete cloud vault record",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }

                if (data.chatFolders.isNotEmpty()) {
                    item(key = "cloud_folders_header") {
                        NexagramSectionHeader(
                            title = "Cloud Chat Folders",
                            badge = "${data.chatFolders.size}",
                        )
                    }

                    items(data.chatFolders, key = { "cloud_folder_${it.id}" }) { folder ->
                        NexagramCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = folder.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    Text(
                                        text = "${folder.safeFilterTypeEnum().label} · ${if (folder.includeMuted) "Includes muted" else "Excludes muted"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (!folder.systemDefault) {
                                    IconButton(
                                        onClick = { viewModel.deleteCloudFolder(folder.id) },
                                        modifier = Modifier.testTag("delete_cloud_folder_${folder.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete cloud folder",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudFeatureBullet(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun formatTimestamp(ts: Timestamp): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(ts.toDate())
