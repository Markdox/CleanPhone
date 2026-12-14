package com.cleanphone.app.ui

import android.app.Application
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cleanphone.app.model.DuplicatePhotoGroup
import com.cleanphone.app.model.LargeFileItem
import com.cleanphone.app.model.OrphanedAppFolder
import com.cleanphone.app.model.PhotoItem
import com.cleanphone.app.model.ScanSummary
import com.cleanphone.app.scanner.DuplicatePhotoScanner
import com.cleanphone.app.scanner.LargeFileScanner
import com.cleanphone.app.scanner.OrphanedAppScanner
import com.cleanphone.app.util.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class CleanPhoneUiState(
    val hasMediaPermissions: Boolean = false,
    val hasAllFilesAccess: Boolean = false,
    val isScanning: Boolean = false,
    val scanStatusMessage: String = "",
    val duplicateGroups: List<DuplicatePhotoGroup> = emptyList(),
    val selectedDuplicateIds: Set<Long> = emptySet(),
    val orphanedFolders: List<OrphanedAppFolder> = emptyList(),
    val isAndroidDataRestricted: Boolean = false,
    val largeFiles: List<LargeFileItem> = emptyList(),
    val largeFileThresholdMb: Int = 50,
    val pendingDeleteSender: IntentSender? = null,
    val pendingDeletePhotoIds: List<Long> = emptyList(),
    val feedbackMessage: String? = null
) {
    val summary: ScanSummary
        get() = ScanSummary(
            duplicateGroupsCount = duplicateGroups.size,
            duplicateFilesCount = duplicateGroups.sumOf { (it.items.size - 1).coerceAtLeast(0) },
            duplicateReclaimableBytes = duplicateGroups.sumOf { it.reclaimableBytes },
            orphanedFoldersCount = orphanedFolders.size,
            orphanedReclaimableBytes = orphanedFolders.sumOf { it.sizeBytes },
            largeFilesCount = largeFiles.size,
            largeFilesTotalBytes = largeFiles.sumOf { it.sizeBytes }
        )

    val selectedDuplicatesBytes: Long
        get() {
            if (selectedDuplicateIds.isEmpty()) return 0L
            return duplicateGroups.sumOf { group ->
                group.items.filter { it.id in selectedDuplicateIds }.sumOf { it.sizeBytes }
            }
        }
}

class CleanPhoneViewModel(application: Application) : AndroidViewModel(application) {

    private val duplicateScanner = DuplicatePhotoScanner(application)
    private val orphanScanner = OrphanedAppScanner(application)
    private val largeFileScanner = LargeFileScanner(application)

    private val _uiState = MutableStateFlow(CleanPhoneUiState())
    val uiState: StateFlow<CleanPhoneUiState> = _uiState.asStateFlow()

    init {
        refreshPermissions()
    }

    fun refreshPermissions() {
        val ctx = getApplication<Application>()
        val mediaOk = PermissionHelper.hasMediaPermissions(ctx)
        val allFilesOk = PermissionHelper.hasAllFilesAccess()
        _uiState.update {
            it.copy(
                hasMediaPermissions = mediaOk,
                hasAllFilesAccess = allFilesOk
            )
        }
    }

    fun startFullScan() {
        val state = _uiState.value
        if (state.isScanning) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    scanStatusMessage = "Analisi foto duplicate..."
                )
            }

            val duplicates = if (PermissionHelper.hasMediaPermissions(getApplication())) {
                duplicateScanner.scan { scanned, total ->
                    _uiState.update {
                        it.copy(scanStatusMessage = "Confronto foto ($scanned / $total)...")
                    }
                }
            } else {
                emptyList()
            }

            _uiState.update { it.copy(scanStatusMessage = "Ricerca residui app disinstallate...") }
            val orphanResult = orphanScanner.scan()

            _uiState.update { it.copy(scanStatusMessage = "Ricerca file molto pesanti...") }
            val minBytes = _uiState.value.largeFileThresholdMb * 1024L * 1024L
            val largeFiles = largeFileScanner.scan(minBytes)

            _uiState.update {
                it.copy(
                    isScanning = false,
                    scanStatusMessage = "",
                    duplicateGroups = duplicates,
                    selectedDuplicateIds = emptySet(),
                    orphanedFolders = orphanResult.folders,
                    isAndroidDataRestricted = orphanResult.isAndroidDataRestricted,
                    largeFiles = largeFiles
                )
            }
        }
    }

    fun updateLargeFileThreshold(mb: Int) {
        _uiState.update { it.copy(largeFileThresholdMb = mb) }
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, scanStatusMessage = "Aggiornamento file >= $mb MB...") }
            val largeFiles = largeFileScanner.scan(mb * 1024L * 1024L)
            _uiState.update {
                it.copy(
                    isScanning = false,
                    scanStatusMessage = "",
                    largeFiles = largeFiles
                )
            }
        }
    }

    fun togglePhotoSelection(photoId: Long) {
        _uiState.update { state ->
            val updated = state.selectedDuplicateIds.toMutableSet()
            if (!updated.add(photoId)) {
                updated.remove(photoId)
            }
            state.copy(selectedDuplicateIds = updated)
        }
    }

    fun selectAllExtraDuplicates() {
        _uiState.update { state ->
            val allExtras = state.duplicateGroups
                .flatMap { group -> group.items.drop(1) }
                .map { it.id }
                .toSet()
            state.copy(selectedDuplicateIds = allExtras)
        }
    }

    fun clearDuplicateSelection() {
        _uiState.update { it.copy(selectedDuplicateIds = emptySet()) }
    }

    fun deleteSelectedDuplicates() {
        val selectedIds = _uiState.value.selectedDuplicateIds
        if (selectedIds.isEmpty()) return

        val itemsToDelete = _uiState.value.duplicateGroups
            .flatMap { it.items }
            .filter { it.id in selectedIds }

        deletePhotos(itemsToDelete)
    }

    private fun deletePhotos(items: List<PhotoItem>) {
        if (items.isEmpty()) return
        val ctx = getApplication<Application>()

        viewModelScope.launch {
            if (PermissionHelper.hasAllFilesAccess()) {
                val deletedIds = withContext(Dispatchers.IO) {
                    val removed = mutableListOf<Long>()
                    val pathsToScan = mutableListOf<String>()
                    items.forEach { item ->
                        val file = File(item.absolutePath)
                        val deleted = if (file.exists()) file.delete() else false
                        if (deleted) {
                            removed.add(item.id)
                            pathsToScan.add(item.absolutePath)
                        } else {
                            // Fallback via ContentResolver
                            val rows = ctx.contentResolver.delete(item.uri, null, null)
                            if (rows > 0) removed.add(item.id)
                        }
                    }
                    if (pathsToScan.isNotEmpty()) {
                        MediaScannerConnection.scanFile(ctx, pathsToScan.toTypedArray(), null, null)
                    }
                    removed
                }
                removeDeletedPhotosFromState(deletedIds.toSet())
                _uiState.update {
                    it.copy(feedbackMessage = "Eliminate ${deletedIds.size} foto duplicate.")
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val uris: List<Uri> = items.map { it.uri }
                val pendingIntent = MediaStore.createDeleteRequest(ctx.contentResolver, uris)
                _uiState.update {
                    it.copy(
                        pendingDeleteSender = pendingIntent.intentSender,
                        pendingDeletePhotoIds = items.map { item -> item.id }
                    )
                }
            } else {
                val deletedIds = withContext(Dispatchers.IO) {
                    items.mapNotNull { item ->
                        val rows = ctx.contentResolver.delete(item.uri, null, null)
                        if (rows > 0) item.id else null
                    }
                }
                removeDeletedPhotosFromState(deletedIds.toSet())
                _uiState.update {
                    it.copy(feedbackMessage = "Eliminate ${deletedIds.size} foto duplicate.")
                }
            }
        }
    }

    fun onSystemDeleteConfirmed(confirmed: Boolean) {
        val ids = _uiState.value.pendingDeletePhotoIds.toSet()
        _uiState.update {
            it.copy(pendingDeleteSender = null, pendingDeletePhotoIds = emptyList())
        }
        if (confirmed && ids.isNotEmpty()) {
            removeDeletedPhotosFromState(ids)
            _uiState.update {
                it.copy(feedbackMessage = "Eliminate ${ids.size} foto duplicate.")
            }
        }
    }

    private fun removeDeletedPhotosFromState(deletedIds: Set<Long>) {
        if (deletedIds.isEmpty()) return
        _uiState.update { state ->
            val updatedGroups = state.duplicateGroups.mapNotNull { group ->
                val remaining = group.items.filterNot { it.id in deletedIds }
                if (remaining.size > 1) group.copy(items = remaining) else null
            }
            state.copy(
                duplicateGroups = updatedGroups,
                selectedDuplicateIds = state.selectedDuplicateIds - deletedIds
            )
        }
    }

    fun deleteOrphanedFolder(folder: OrphanedAppFolder) {
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) {
                File(folder.absolutePath).deleteRecursively()
            }
            if (success) {
                _uiState.update { state ->
                    state.copy(
                        orphanedFolders = state.orphanedFolders.filterNot {
                            it.absolutePath == folder.absolutePath
                        },
                        feedbackMessage = "Cartella residua di ${folder.probableAppName} eliminata."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        feedbackMessage = "Impossibile eliminare la cartella. Verifica il permesso 'Accesso a tutti i file'."
                    )
                }
            }
        }
    }

    fun deleteLargeFile(item: LargeFileItem) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val deleted = withContext(Dispatchers.IO) {
                val file = File(item.absolutePath)
                val ok = if (file.exists()) file.delete() else false
                if (ok) {
                    MediaScannerConnection.scanFile(ctx, arrayOf(item.absolutePath), null, null)
                    true
                } else if (item.mediaUri != null) {
                    ctx.contentResolver.delete(item.mediaUri, null, null) > 0
                } else {
                    false
                }
            }

            if (deleted) {
                _uiState.update { state ->
                    state.copy(
                        largeFiles = state.largeFiles.filterNot {
                            it.absolutePath == item.absolutePath
                        },
                        feedbackMessage = "File ${item.name} eliminato."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        feedbackMessage = "Impossibile eliminare ${item.name}. Concedi 'Accesso a tutti i file'."
                    )
                }
            }
        }
    }

    fun consumeFeedbackMessage() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }
}
