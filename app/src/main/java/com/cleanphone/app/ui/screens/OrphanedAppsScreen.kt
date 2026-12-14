package com.cleanphone.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AppShortcut
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cleanphone.app.model.OrphanedAppFolder
import com.cleanphone.app.ui.components.ConfirmDeleteDialog
import com.cleanphone.app.ui.components.EmptyResultCard
import com.cleanphone.app.ui.components.InfoBanner
import com.cleanphone.app.ui.components.LocationBadge
import com.cleanphone.app.util.FormatUtils

@Composable
fun OrphanedAppsScreen(
    folders: List<OrphanedAppFolder>,
    isAndroidDataRestricted: Boolean,
    hasScannedOnce: Boolean,
    onDeleteFolder: (OrphanedAppFolder) -> Unit
) {
    var pendingDelete by remember { mutableStateOf<OrphanedAppFolder?>(null) }

    pendingDelete?.let { folder ->
        ConfirmDeleteDialog(
            title = "Eliminare i residui di ${folder.probableAppName}?",
            message = "Verrà eliminata la cartella ${folder.displayPath} (${folder.fileCount} file, ${FormatUtils.formatBytes(folder.sizeBytes)}). L'app (${folder.packageName}) non risulta installata.",
            onConfirm = {
                pendingDelete = null
                onDeleteFolder(folder)
            },
            onDismiss = { pendingDelete = null }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isAndroidDataRestricted) {
            item {
                InfoBanner(
                    text = "Nota Android 13+: il sistema blocca l'accesso diretto a Android/data per le app di terze parti. Sono comunque stati controllati Android/obb, Android/media e le cartelle residue nella memoria principale."
                )
            }
        }

        if (folders.isEmpty()) {
            item {
                EmptyResultCard(
                    icon = if (hasScannedOnce) Icons.Outlined.CheckCircle else Icons.Outlined.AppShortcut,
                    title = if (hasScannedOnce) "Nessun residuo di app disinstallate" else "Avvia una scansione",
                    description = if (hasScannedOnce) {
                        "Non sono state trovate cartelle appartenenti ad app non più installate nelle posizioni accessibili."
                    } else {
                        "Premi 'Scansiona' in alto per confrontare le cartelle delle app presenti in memoria con le app effettivamente installate."
                    }
                )
            }
        } else {
            val totalBytes = folders.sumOf { it.sizeBytes }
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "${folders.size} cartelle di app non più presenti",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Spazio occupato dai residui: ${FormatUtils.formatBytes(totalBytes)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            items(folders, key = { it.absolutePath }) { folder ->
                OrphanedFolderCard(
                    folder = folder,
                    onDeleteClick = { pendingDelete = folder }
                )
            }
        }
    }
}

@Composable
private fun OrphanedFolderCard(
    folder: OrphanedAppFolder,
    onDeleteClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = folder.probableAppName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = folder.packageName,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = FormatUtils.formatBytes(folder.sizeBytes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${folder.sourceLabel} • ${folder.fileCount} file",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            LocationBadge(path = folder.displayPath)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ultima modifica: ${FormatUtils.formatDate(folder.lastModifiedMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onDeleteClick,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Elimina")
                }
            }
        }
    }
}
