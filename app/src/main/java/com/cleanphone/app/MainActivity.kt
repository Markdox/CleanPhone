package com.cleanphone.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AppShortcut
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cleanphone.app.model.LargeFileItem
import com.cleanphone.app.ui.CleanPhoneViewModel
import com.cleanphone.app.ui.components.PermissionSetupCard
import com.cleanphone.app.ui.screens.DuplicatesScreen
import com.cleanphone.app.ui.screens.LargeFilesScreen
import com.cleanphone.app.ui.screens.OrphanedAppsScreen
import com.cleanphone.app.ui.theme.CleanPhoneTheme
import com.cleanphone.app.util.PermissionHelper
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CleanPhoneTheme {
                CleanPhoneApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CleanPhoneApp(viewModel: CleanPhoneViewModel = viewModel()) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var hasScannedOnce by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissions()
    }

    val allFilesAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissions()
    }

    val deleteSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onSystemDeleteConfirmed(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(state.pendingDeleteSender) {
        val sender = state.pendingDeleteSender ?: return@LaunchedEffect
        deleteSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }

    LaunchedEffect(state.feedbackMessage) {
        val msg = state.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeFeedbackMessage()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "CleanPhone",
                            fontWeight = FontWeight.Bold
                        )
                        if (state.isScanning && state.scanStatusMessage.isNotEmpty()) {
                            Text(
                                text = state.scanStatusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                actions = {
                    Button(
                        onClick = {
                            hasScannedOnce = true
                            viewModel.startFullScan()
                        },
                        enabled = !state.isScanning,
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null)
                        Text(
                            text = if (state.isScanning) "Analisi..." else "Scansiona",
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (state.summary.duplicateFilesCount > 0) {
                                    Badge { Text("${state.summary.duplicateFilesCount}") }
                                }
                            }
                        ) {
                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = "Duplicate")
                        }
                    },
                    label = { Text("Foto Duplicate") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (state.summary.orphanedFoldersCount > 0) {
                                    Badge { Text("${state.summary.orphanedFoldersCount}") }
                                }
                            }
                        ) {
                            Icon(Icons.Outlined.AppShortcut, contentDescription = "App Rimosse")
                        }
                    },
                    label = { Text("App Rimosse") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (state.summary.largeFilesCount > 0) {
                                    Badge { Text("${state.summary.largeFilesCount}") }
                                }
                            }
                        ) {
                            Icon(Icons.Outlined.Storage, contentDescription = "File Pesanti")
                        }
                    },
                    label = { Text("File Pesanti") }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (state.isScanning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            PermissionSetupCard(
                hasMediaPermissions = state.hasMediaPermissions,
                hasAllFilesAccess = state.hasAllFilesAccess,
                onRequestMediaPermissions = {
                    mediaPermissionLauncher.launch(PermissionHelper.requiredMediaPermissions())
                },
                onRequestAllFilesAccess = {
                    allFilesAccessLauncher.launch(PermissionHelper.buildAllFilesAccessIntent(context))
                }
            )

            when (selectedTab) {
                0 -> DuplicatesScreen(
                    groups = state.duplicateGroups,
                    selectedIds = state.selectedDuplicateIds,
                    selectedBytes = state.selectedDuplicatesBytes,
                    hasScannedOnce = hasScannedOnce,
                    onToggleSelection = viewModel::togglePhotoSelection,
                    onSelectAllCopies = viewModel::selectAllExtraDuplicates,
                    onClearSelection = viewModel::clearDuplicateSelection,
                    onDeleteSelected = viewModel::deleteSelectedDuplicates
                )

                1 -> OrphanedAppsScreen(
                    folders = state.orphanedFolders,
                    isAndroidDataRestricted = state.isAndroidDataRestricted,
                    hasScannedOnce = hasScannedOnce,
                    onDeleteFolder = viewModel::deleteOrphanedFolder
                )

                2 -> LargeFilesScreen(
                    files = state.largeFiles,
                    thresholdMb = state.largeFileThresholdMb,
                    hasScannedOnce = hasScannedOnce,
                    onThresholdChange = viewModel::updateLargeFileThreshold,
                    onOpenFile = { item -> openLargeFile(context, item) },
                    onDeleteFile = viewModel::deleteLargeFile
                )
            }
        }
    }
}

private fun openLargeFile(context: android.content.Context, item: LargeFileItem) {
    try {
        val file = File(item.absolutePath)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val mime = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(item.extension) ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Apri con"))
    } catch (_: Exception) {
    }
}
