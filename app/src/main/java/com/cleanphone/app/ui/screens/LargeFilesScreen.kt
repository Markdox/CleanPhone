package com.cleanphone.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cleanphone.app.model.LargeFileCategory
import com.cleanphone.app.model.LargeFileItem
import com.cleanphone.app.ui.components.ConfirmDeleteDialog
import com.cleanphone.app.ui.components.EmptyResultCard
import com.cleanphone.app.ui.components.LocationBadge
import com.cleanphone.app.util.FormatUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LargeFilesScreen(
    files: List<LargeFileItem>,
    thresholdMb: Int,
    hasScannedOnce: Boolean,
    onThresholdChange: (Int) -> Unit,
    onOpenFile: (LargeFileItem) -> Unit,
    onDeleteFile: (LargeFileItem) -> Unit
) {
    var pendingDelete by remember { mutableStateOf<LargeFileItem?>(null) }

    pendingDelete?.let { file ->
        ConfirmDeleteDialog(
            title = "Eliminare ${file.name}?",
            message = "Dimensione: ${FormatUtils.formatBytes(file.sizeBytes)}\nPosizione: ${file.displayLocation}\nTipo: ${file.contextDescription}",
            onConfirm = {
                pendingDelete = null
                onDeleteFile(file)
            },
            onDismiss = { pendingDelete = null }
        )
    }

    val thresholds = listOf(50, 100, 250, 500)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Soglia dimensione minima:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    thresholds.forEach { mb ->
                        FilterChip(
                            selected = thresholdMb == mb,
                            onClick = { onThresholdChange(mb) },
                            label = { Text("≥ $mb MB") }
                        )
                    }
                }
            }
        }

        if (files.isEmpty()) {
            item {
                EmptyResultCard(
                    icon = if (hasScannedOnce) Icons.Outlined.CheckCircle else Icons.Outlined.Storage,
                    title = if (hasScannedOnce) "Nessun file ≥ $thresholdMb MB" else "Avvia una scansione",
                    description = if (hasScannedOnce) {
                        "Non ci sono file così grandi nella memoria accessibile. Puoi abbassare la soglia qui sopra."
                    } else {
                        "Premi 'Scansiona' in alto per trovare i file più pesanti, vedere dove si trovano e a cosa si riferiscono."
                    }
                )
            }
        } else {
            val totalSize = files.sumOf { it.sizeBytes }
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "${files.size} file molto pesanti trovati",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Spazio totale occupato: ${FormatUtils.formatBytes(totalSize)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            items(files, key = { it.absolutePath }) { file ->
                LargeFileCard(
                    item = file,
                    onOpenClick = { onOpenFile(file) },
                    onDeleteClick = { pendingDelete = file }
                )
            }
        }
    }
}

@Composable
private fun LargeFileCard(
    item: LargeFileItem,
    onOpenClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = categoryIcon(item.category),
                    contentDescription = item.category.label,
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = item.category.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = FormatUtils.formatBytes(item.sizeBytes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "A cosa si riferisce: ${item.contextDescription}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(6.dp))
            LocationBadge(path = item.displayLocation)

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Modificato: ${FormatUtils.formatDate(item.lastModifiedMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = onOpenClick) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Apri")
                    }
                    OutlinedButton(
                        onClick = onDeleteClick,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Elimina")
                    }
                }
            }
        }
    }
}

private fun categoryIcon(category: LargeFileCategory): ImageVector {
    return when (category) {
        LargeFileCategory.VIDEO -> Icons.Outlined.VideoFile
        LargeFileCategory.APK -> Icons.Outlined.Android
        LargeFileCategory.ARCHIVE -> Icons.Outlined.FolderZip
        LargeFileCategory.DOCUMENT -> Icons.Outlined.Description
        LargeFileCategory.BACKUP_OR_IMAGE -> Icons.Outlined.Archive
        LargeFileCategory.AUDIO -> Icons.Outlined.AudioFile
        LargeFileCategory.APP_DATA -> Icons.Outlined.Storage
        LargeFileCategory.OTHER -> Icons.Outlined.InsertDriveFile
    }
}
