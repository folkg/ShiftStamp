package com.shiftcalendar.app.ui.shifttypes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shiftcalendar.app.ui.home.formatDetailedSchedule
import com.shiftcalendar.app.ui.theme.ShiftMotion
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.time.ScheduleCalculator

@Composable
fun ShiftTypesRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ShiftTypesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ShiftTypesScreen(
        uiState = uiState,
        onBack = onBack,
        onCreateType = viewModel::createType,
        onUpdateType = viewModel::updateType,
        onMoveType = viewModel::moveType,
        onRequestDelete = viewModel::requestDelete,
        onDismissDeleteBlockDialog = viewModel::dismissDeleteBlocked,
        onDismissError = viewModel::dismissError,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShiftTypesScreen(
    uiState: ShiftTypesUiState,
    onBack: () -> Unit,
    onCreateType: (ShiftTypeDraft) -> Unit,
    onUpdateType: (ShiftType, ShiftTypeDraft) -> Unit,
    onMoveType: (Int, Int) -> Unit,
    onRequestDelete: (ShiftType) -> Unit,
    onDismissDeleteBlockDialog: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingType by remember { mutableStateOf<ShiftType?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(text = "Shift Types") },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("shift_types_back_btn")) {
                            Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("add_shift_type_fab"),
                ) {
                    Icon(imageVector = Icons.Filled.Add, contentDescription = "Add shift type")
                }
            },
        ) { innerPadding ->
            if (uiState.shiftTypes.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Tap + to add your first shift type.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentPadding =
                        PaddingValues(
                            start = 16.dp,
                            top = 16.dp,
                            end = 16.dp,
                            bottom = FAB_CLEARANCE_BOTTOM_DP.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(
                        items = uiState.shiftTypes,
                        key = { _, item -> item.id.value },
                    ) { index, shiftType ->
                        ShiftTypeRowCard(
                            shiftType = shiftType,
                            canMoveUp = index > 0,
                            canMoveDown = index < uiState.shiftTypes.lastIndex,
                            onMoveUp = { onMoveType(index, -1) },
                            onMoveDown = { onMoveType(index, 1) },
                            onEdit = { editingType = shiftType },
                            onDelete = { onRequestDelete(shiftType) },
                            modifier =
                                Modifier.animateItem(
                                    placementSpec = ShiftMotion.spatialIntOffset(),
                                ),
                        )
                    }
                }
            }
        }

        if (showCreateDialog) {
            ShiftTypeEditorDialog(
                existingType = null,
                onSave = { draft ->
                    onCreateType(draft)
                    showCreateDialog = false
                },
                onDismiss = { showCreateDialog = false },
            )
        }

        editingType?.let { target ->
            ShiftTypeEditorDialog(
                existingType = target,
                onSave = { draft ->
                    onUpdateType(target, draft)
                    editingType = null
                },
                onDismiss = { editingType = null },
            )
        }

        uiState.deleteBlockedType?.let { blocked ->
            AlertDialog(
                onDismissRequest = onDismissDeleteBlockDialog,
                modifier = Modifier.testTag("delete_blocked_dialog"),
                title = { Text(text = "Cannot delete ${blocked.name}") },
                text = {
                    Text(
                        text =
                            "This shift type is currently assigned to one or more shifts on your calendar. " +
                                "Clear or reassign those shifts before deleting it.",
                    )
                },
                confirmButton = {
                    TextButton(onClick = onDismissDeleteBlockDialog) { Text(text = "OK") }
                },
            )
        }

        uiState.errorMessage?.let { message ->
            AlertDialog(
                onDismissRequest = onDismissError,
                title = { Text(text = "Update Notice") },
                text = { Text(text = message) },
                confirmButton = {
                    TextButton(onClick = onDismissError) { Text(text = "OK") }
                },
            )
        }
    }
}

@Composable
private fun ShiftTypeRowCard(
    shiftType: ShiftType,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fgColor =
        if (ScheduleCalculator.shouldUseLightForeground(shiftType.color)) {
            Color.White
        } else {
            Color(DARK_TILE_INK_ARGB)
        }

    Card(
        onClick = onEdit,
        modifier = modifier.fillMaxWidth().testTag("type_row_${shiftType.shortCode.value}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(width = 56.dp, height = 40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(shiftType.color.value)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = shiftType.shortCode.value,
                    color = fgColor,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = shiftType.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = formatDetailedSchedule(shiftType.defaultSchedule),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                Icon(imageVector = Icons.Filled.ArrowUpward, contentDescription = "Move up")
            }
            IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                Icon(imageVector = Icons.Filled.ArrowDownward, contentDescription = "Move down")
            }
            IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_type_${shiftType.shortCode.value}")) {
                Icon(imageVector = Icons.Filled.DeleteOutline, contentDescription = "Delete")
            }
        }
    }
}

private const val FAB_CLEARANCE_BOTTOM_DP = 88
private const val DARK_TILE_INK_ARGB = 0xFF111318
