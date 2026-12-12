@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.meld.drive.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.meld.drive.DriveAuth
import com.meld.drive.DriveConnectionState
import com.meld.drive.DriveFolder
import com.meld.drive.DriveLibraryStore
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.account
import com.metrolist.shared.generated.resources.meld_drive_choose_folders
import com.metrolist.shared.generated.resources.meld_drive_client_id
import com.metrolist.shared.generated.resources.meld_drive_client_secret
import com.metrolist.shared.generated.resources.meld_drive_connect
import com.metrolist.shared.generated.resources.meld_drive_connected
import com.metrolist.shared.generated.resources.meld_drive_connected_as
import com.metrolist.shared.generated.resources.meld_drive_connecting
import com.metrolist.shared.generated.resources.meld_drive_disconnect
import com.metrolist.shared.generated.resources.meld_drive_disconnect_confirm
import com.metrolist.shared.generated.resources.meld_drive_done
import com.metrolist.shared.generated.resources.meld_drive_folder_up
import com.metrolist.shared.generated.resources.meld_drive_folders
import com.metrolist.shared.generated.resources.meld_drive_folders_selected
import com.metrolist.shared.generated.resources.meld_drive_indexed_count
import com.metrolist.shared.generated.resources.meld_drive_no_folders
import com.metrolist.shared.generated.resources.meld_drive_overview
import com.metrolist.shared.generated.resources.meld_drive_sync_now
import com.metrolist.shared.generated.resources.meld_drive_syncing
import com.metrolist.shared.generated.resources.meld_drive_title
import com.metrolist.shared.generated.resources.meld_spotify_status_not_connected
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.settings.SettingsPageId
import com.metrolist.shared.ui.settings.SettingsTone
import com.metrolist.shared.ui.settings.SettingsUiRegistryBuilder
import com.metrolist.shared.ui.settings.settingsPageSubtitle
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

@Composable
@NonRestartableComposable
internal fun SettingsUiRegistryBuilder.googleDrivePage(): SettingsPageId? {
    val auth = remember { KoinPlatform.getKoin().getOrNull<DriveAuth>() }
    val store = remember { KoinPlatform.getKoin().getOrNull<DriveLibraryStore>() }
    if (auth == null || store == null) return null

    val connState by auth.state.collectAsState()
    val syncState by store.syncState.collectAsState()
    val selectedFolders by store.selectedFolders.collectAsState()

    val status =
        when (val current = connState) {
            is DriveConnectionState.Connected -> current.email ?: stringResource(Res.string.meld_drive_connected)
            DriveConnectionState.Connecting -> stringResource(Res.string.meld_drive_connecting)
            else -> stringResource(Res.string.meld_spotify_status_not_connected)
        }

    page(
        id = SettingsPageId.GOOGLE_DRIVE,
        title = stringResource(Res.string.meld_drive_title),
        subtitle = settingsPageSubtitle(stringResource(Res.string.meld_drive_overview), status),
        icon = MetrolistIcons.Outlined.CloudUpload,
        tone = SettingsTone.BLUE,
    ) {
        group("driveAccount", stringResource(Res.string.account)) {
            when (val current = connState) {
                is DriveConnectionState.Connected -> {
                    action(
                        id = "driveDisconnect",
                        title =
                            current.email?.let { stringResource(Res.string.meld_drive_connected_as, it) }
                                ?: stringResource(Res.string.meld_drive_connected),
                        valueLabel = stringResource(Res.string.meld_drive_disconnect),
                        confirmationMessage = stringResource(Res.string.meld_drive_disconnect_confirm),
                        onClick = {
                            auth.disconnect()
                            store.clearAll()
                        },
                    )
                }

                else -> {
                    custom("driveCredentials", stringResource(Res.string.meld_drive_connect)) {
                        DriveCredentialsForm(
                            auth = auth,
                            connecting = current is DriveConnectionState.Connecting,
                            errorMessage = (current as? DriveConnectionState.Failed)?.message,
                        )
                    }
                }
            }
        }

        if (connState is DriveConnectionState.Connected) {
            group("driveFolders", stringResource(Res.string.meld_drive_folders)) {
                custom("driveFolderPicker", stringResource(Res.string.meld_drive_choose_folders)) {
                    DriveFolderControls(
                        store = store,
                        selectedFolders = selectedFolders,
                        syncing = syncState.syncing,
                        indexedCount = syncState.indexedCount,
                        syncError = syncState.error,
                    )
                }
            }
        }
    }

    return SettingsPageId.GOOGLE_DRIVE
}

@Composable
private fun DriveCredentialsForm(
    auth: DriveAuth,
    connecting: Boolean,
    errorMessage: String?,
) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    var clientId by remember { mutableStateOf(auth.clientId) }
    var clientSecret by remember { mutableStateOf(auth.clientSecret) }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = clientId,
            onValueChange = {
                clientId = it
                auth.saveCredentials(it, clientSecret)
            },
            label = { Text(stringResource(Res.string.meld_drive_client_id)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = clientSecret,
            onValueChange = {
                clientSecret = it
                auth.saveCredentials(clientId, it)
            },
            label = { Text(stringResource(Res.string.meld_drive_client_secret)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Button(
            onClick = {
                auth.saveCredentials(clientId, clientSecret)
                scope.launch {
                    auth.signIn { url -> uriHandler.openUri(url) }
                }
            },
            enabled = !connecting && clientId.isNotBlank(),
        ) {
            Text(
                stringResource(
                    if (connecting) Res.string.meld_drive_connecting else Res.string.meld_drive_connect,
                ),
            )
        }
    }
}

@Composable
private fun DriveFolderControls(
    store: DriveLibraryStore,
    selectedFolders: List<DriveFolder>,
    syncing: Boolean,
    indexedCount: Int,
    syncError: String?,
) {
    var showPicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(Res.string.meld_drive_folders_selected, selectedFolders.size),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (selectedFolders.isNotEmpty()) {
            Text(
                text = selectedFolders.joinToString(", ") { it.name },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = stringResource(Res.string.meld_drive_indexed_count, indexedCount),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!syncError.isNullOrBlank()) {
            Text(
                text = syncError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { showPicker = true }) {
                Text(stringResource(Res.string.meld_drive_choose_folders))
            }
            Button(
                onClick = store::syncNow,
                enabled = !syncing && selectedFolders.isNotEmpty(),
            ) {
                Text(stringResource(if (syncing) Res.string.meld_drive_syncing else Res.string.meld_drive_sync_now))
            }
        }
    }

    if (showPicker) {
        DriveFolderPickerDialog(
            store = store,
            selectedFolders = selectedFolders,
            onDismiss = { showPicker = false },
        )
    }
}

@Composable
private fun DriveFolderPickerDialog(
    store: DriveLibraryStore,
    selectedFolders: List<DriveFolder>,
    onDismiss: () -> Unit,
) {
    val rootTitle = stringResource(Res.string.meld_drive_title)
    val stack = remember { mutableStateListOf(DriveFolder("root", rootTitle)) }
    val currentParent = stack.last()
    var folders by remember { mutableStateOf<List<DriveFolder>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(currentParent.id) {
        loading = true
        error = null
        store
            .listFolders(currentParent.id)
            .onSuccess { folders = it }
            .onFailure { error = it.message ?: "Failed" }
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(currentParent.name) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (stack.size > 1) {
                    TextButton(onClick = { stack.removeAt(stack.lastIndex) }) {
                        Text(stringResource(Res.string.meld_drive_folder_up))
                    }
                }
                when {
                    loading -> CircularProgressIndicator()
                    error != null -> Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    folders.isEmpty() -> Text(stringResource(Res.string.meld_drive_no_folders))
                    else -> {
                        LazyColumn(modifier = Modifier.fillMaxWidth()) {
                            items(folders, key = { it.id }) { folder ->
                                val checked = selectedFolders.any { it.id == folder.id }
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable { stack.add(folder) }
                                            .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = folder.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { store.toggleFolder(folder) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.meld_drive_done))
            }
        },
    )
}
