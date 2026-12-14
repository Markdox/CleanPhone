package com.cleanphone.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleanphone.app.model.DuplicatePhotoGroup
import com.cleanphone.app.model.PhotoItem
import com.cleanphone.app.ui.components.ConfirmDeleteDialog
import com.cleanphone.app.ui.components.EmptyResultCard
import com.cleanphone.app.ui.components.LocationBadge
import com.cleanphone.app.util.FormatUtils

@Composable
fun DuplicatesScreen(
    groups: List<DuplicatePhotoGroup>,
    selectedIds: Set<Long>,
    selectedBytes: Long,
    hasScannedOnce: Boolean,
    onToggleSelection: (Long) -> Unit,
    onSelectAllCopies: () -> Unit,
    onClearSelection: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    var showConfirmDialog by remember { mutableStateOf(false) }

    if (showConfirmDialog) {
        ConfirmDeleteDialog(
            title = "Eliminare ${selectedIds.size} foto?",
            message = "Verranno eliminate definitivamente ${selectedIds.size} foto duplicate, liberando ${FormatUtils.formatBytes(selectedBytes)}.",
            onConfirm = {
                showConfirmDialog = false
                onDeleteSelected()
            },
            onDismiss = { showConfirmDialog = false }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (groups.isEmpty()) {
            EmptyResultCard(
                icon = if (hasScannedOnce) Icons.Outlined.CheckCircle else Icons.Outlined.PhotoLibrary,
                title = if (hasScannedOnce) "Nessuna foto duplicata trovata" else "Avvia una scansione",
                description = if (hasScannedOnce) {
                    "Ottimo! Non risultano foto identiche duplicate nella memoria."
                } else {
                    "Premi 'Scansiona' in alto per cercare foto identiche duplicate e vedere esattamente in quali cartelle si trovano."
                }
            )
        } else {
            val totalReclaimable = groups.sumOf { it.reclaimableBytes }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = if (selectedIds.isNotEmpty()) 96.dp else 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "${groups.size} gruppi di foto duplicate",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Spazio recuperabile: ${FormatUtils.formatBytes(totalReclaimable)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onSelectAllCopies) {
                                    Text("Seleziona tutte le copie")
                                }
                                if (selectedIds.isNotEmpty()) {
                                    OutlinedButton(onClick = onClearSelection) {
                                        Text("Deseleziona")
                                    }
                                }
                            }
                        }
                    }
                }

                items(groups, key = { it.hash + it.fileSizeBytes }) { group ->
                    DuplicateGroupCard(
                        group = group,
                        selectedIds = selectedIds,
                        onToggleSelection = onToggleSelection
                    )
                }
            }
        }

        if (selectedIds.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "${selectedIds.size} selezionate",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Liberi ${FormatUtils.formatBytes(selectedBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Button(
                        onClick = { showConfirmDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Elimina")
                    }
                }
            }
        }
    }
}

@Composable
private fun DuplicateGroupCard(
    group: DuplicatePhotoGroup,
    selectedIds: Set<Long>,
    onToggleSelection: (Long) -> Unit
) {
    val firstPhoto = group.items.first()
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = firstPhoto.uri,
                    contentDescription = firstPhoto.name,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${group.items.size} copie identiche",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${FormatUtils.formatBytes(group.fileSizeBytes)} ciascuna • Recuperabili ${FormatUtils.formatBytes(group.reclaimableBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (firstPhoto.width > 0 && firstPhoto.height > 0) {
                        Text(
                            text = "Risoluzione: ${firstPhoto.width} × ${firstPhoto.height} px",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider()

            group.items.forEachIndexed { index, item ->
                DuplicatePhotoRow(
                    item = item,
                    isOriginal = index == 0,
                    isSelected = item.id in selectedIds,
                    onToggle = { onToggleSelection(item.id) }
                )
                if (index < group.items.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun DuplicatePhotoRow(
    item: PhotoItem,
    isOriginal: Boolean,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Checkbox(
            checked = isSelected,
            onCheckedChange = { onToggle() }
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isOriginal) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    }
                ) {
                    Text(
                        text = if (isOriginal) "Più vecchia" else "Duplicato",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOriginal) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            LocationBadge(path = item.folderPath)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Data: ${FormatUtils.formatDate(item.dateModifiedMillis)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
