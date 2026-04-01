package com.appcloner.ui.clonemanager

import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.rememberAsyncImagePainter
import com.appcloner.data.model.CloneStatus


@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CloneManagerScreen(
    onNavigateBack: () -> Unit,
    viewModel: CloneManagerViewModel = hiltViewModel()
) {
    val clones by viewModel.clones.collectAsState()
    val selectedClones by viewModel.selectedClones.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showSingleDeleteDialog by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (selectedClones.isNotEmpty()) "${selectedClones.size} selected"
                        else "My Clones (${clones.size})"
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (selectedClones.isNotEmpty()) viewModel.clearSelection()
                        else onNavigateBack()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (selectedClones.isNotEmpty()) {
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete selected")
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.cleanupUninstalledClones() },
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (clones.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "No clones yet",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Pull down to refresh",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                items(clones, key = { it.record.clonePackage }) { item ->
                    CloneCard(
                        item = item,
                        isSelected = item.record.clonePackage in selectedClones,
                        onClick = {
                            if (selectedClones.isNotEmpty()) {
                                viewModel.toggleSelection(item.record.clonePackage)
                            } else {
                                // Launch the cloned app
                                val intent = context.packageManager.getLaunchIntentForPackage(item.record.clonePackage)
                                if (intent != null) {
                                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    context.startActivity(intent)
                                }
                            }
                        },
                        onLongClick = {
                            viewModel.toggleSelection(item.record.clonePackage)
                        },
                        onLaunch = {
                            val intent = context.packageManager.getLaunchIntentForPackage(item.record.clonePackage)
                            if (intent != null) {
                                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            }
                        },
                        onDelete = { showSingleDeleteDialog = item.record.clonePackage }
                    )
                }
            }
            } // else (LazyColumn)
        } // PullToRefreshBox

        // Batch delete dialog
        if (showDeleteDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteDialog = false },
                title = { Text("Uninstall Clones") },
                text = { Text("Uninstall ${selectedClones.size} selected clone(s)? This will remove the cloned apps from your device.") },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.deleteSelectedClones()
                        showDeleteDialog = false
                    }) {
                        Text("Uninstall", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Single clone delete dialog — asks remove from list vs uninstall
        showSingleDeleteDialog?.let { clonePackage ->
            AlertDialog(
                onDismissRequest = { showSingleDeleteDialog = null },
                title = { Text("Remove Clone") },
                text = { Text("What would you like to do with this clone?") },
                confirmButton = {
                    TextButton(onClick = {
                        // Launch system uninstall — DB record removed only
                        // when the system confirms the app is actually removed
                        val intent = viewModel.getUninstallIntent(clonePackage)
                        context.startActivity(intent)
                        showSingleDeleteDialog = null
                    }) {
                        Text("Uninstall from device", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        viewModel.removeFromList(clonePackage)
                        showSingleDeleteDialog = null
                    }) {
                        Text("Remove from list only")
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CloneCard(
    item: CloneUiItem,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onLaunch: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected)
                MaterialTheme.colorScheme.primaryContainer
            else
                MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // App icon with optional tint
            Image(
                painter = rememberAsyncImagePainter(model = item.icon),
                contentDescription = item.record.displayName,
                modifier = Modifier.size(48.dp),
                colorFilter = item.record.iconTint?.let {
                    androidx.compose.ui.graphics.ColorFilter.tint(
                        Color(it).copy(alpha = 0.6f),
                        blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop
                    )
                }
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.record.displayName,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    // Health status dot
                    StatusDot(status = item.record.cloneStatus)
                }

                Text(
                    text = item.record.clonePackage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Tag chip
                item.record.tag?.let { tag ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = item.record.tagColor?.let { Color(it) }
                            ?: MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                // Storage info
                if (item.storageInfo.totalBytes > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatBytes(item.storageInfo.totalBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Update available badge
                if (item.record.updateAvailable) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = "Update available",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            IconButton(onClick = onLaunch) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = "Launch",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Uninstall",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatusDot(status: CloneStatus) {
    val color = when (status) {
        CloneStatus.HEALTHY -> Color(0xFF4CAF50)
        CloneStatus.DEGRADED -> Color(0xFFFFC107)
        CloneStatus.MISSING -> Color(0xFFF44336)
    }
    Surface(
        shape = CircleShape,
        color = color,
        modifier = Modifier.size(8.dp)
    ) {}
}

private fun formatBytes(bytes: Long): String {
    return when {
        bytes >= 1_073_741_824 -> "%.1f GB".format(bytes / 1_073_741_824.0)
        bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1_048_576.0)
        bytes >= 1_024 -> "%.1f KB".format(bytes / 1_024.0)
        else -> "$bytes B"
    }
}
