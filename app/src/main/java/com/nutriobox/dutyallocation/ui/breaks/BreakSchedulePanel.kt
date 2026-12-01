package com.nutriobox.dutyallocation.ui.breaks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nutriobox.dutyallocation.data.breaks.BreakType
import com.nutriobox.dutyallocation.data.breaks.BreakWindow
import com.nutriobox.dutyallocation.data.breaks.Shift
import com.nutriobox.dutyallocation.ui.theme.NumberStyle
import java.time.LocalTime

private data class TimeEdit(val type: BreakType, val isStart: Boolean, val initial: LocalTime)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BreakSchedulePanel(viewModel: BreakViewModel) {
    val shift by viewModel.selectedShift.collectAsStateWithLifecycle()
    val schedule by viewModel.currentSchedule.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<TimeEdit?>(null) }
    var saved by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                "Shift",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Shift.entries.forEach { s ->
                    FilterChip(
                        selected = s == shift,
                        onClick = { viewModel.selectShift(s); saved = false },
                        label = { Text(s.label) },
                        colors = FilterChipDefaults.filterChipColors()
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                shift.timing,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Meal & tea breaks",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        items(schedule.windows, key = { it.type.name }) { window ->
            WindowCard(
                window = window,
                onEditStart = { editing = TimeEdit(window.type, true, window.start); saved = false },
                onEditEnd = { editing = TimeEdit(window.type, false, window.end); saved = false },
                onAllocatedDelta = { d -> viewModel.setAllocated(window.type, window.allocatedMins + d); saved = false }
            )
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text("Washroom breaks", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            WashroomCard(
                perBreakMins = schedule.washroom.perBreakMins,
                count = schedule.washroom.count,
                total = schedule.washroom.totalMins,
                onPerBreakDelta = { d ->
                    viewModel.setWashroom(schedule.washroom.perBreakMins + d, schedule.washroom.count); saved = false
                },
                onCountDelta = { d ->
                    viewModel.setWashroom(schedule.washroom.perBreakMins, schedule.washroom.count + d); saved = false
                }
            )
        }

        item {
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { saved = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                if (saved) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (saved) "Saved" else "Save schedule")
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "The break logic will run off these timings.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    editing?.let { edit ->
        val state = rememberTimePickerState(
            initialHour = edit.initial.hour,
            initialMinute = edit.initial.minute,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { editing = null },
            confirmButton = {
                TextButton(onClick = {
                    val picked = LocalTime.of(state.hour, state.minute)
                    val w = schedule.windows.first { it.type == edit.type }
                    if (edit.isStart) viewModel.setWindowTimes(edit.type, picked, w.end)
                    else viewModel.setWindowTimes(edit.type, w.start, picked)
                    editing = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
            title = { Text("${edit.type.label} · ${if (edit.isStart) "start" else "end"}") },
            text = { TimePicker(state = state) }
        )
    }
}

@Composable
private fun WindowCard(
    window: BreakWindow,
    onEditStart: () -> Unit,
    onEditEnd: () -> Unit,
    onAllocatedDelta: (Int) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    window.type.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (window.batched) {
                    Box(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            "50 / 50 batches",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Window",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(66.dp)
                )
                OutlinedButton(onClick = onEditStart) { Text(window.start.clock()) }
                Text("  –  ", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = onEditEnd) { Text(window.end.clock()) }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Allowed",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(66.dp)
                )
                Stepper(value = window.allocatedMins.toString(), onMinus = { onAllocatedDelta(-5) }, onPlus = { onAllocatedDelta(5) })
                Text("  min", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                if (window.windowMins != window.allocatedMins) {
                    Text(
                        "window ${window.windowMins}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun WashroomCard(
    perBreakMins: Int,
    count: Int,
    total: Int,
    onPerBreakDelta: (Int) -> Unit,
    onCountDelta: (Int) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Each break", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Stepper(value = perBreakMins.toString(), onMinus = { onPerBreakDelta(-1) }, onPlus = { onPerBreakDelta(1) })
                Text("  min", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("No. allowed", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Stepper(value = count.toString(), onMinus = { onCountDelta(-1) }, onPlus = { onCountDelta(1) })
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Total per shift", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("$total min", style = NumberStyle.copy(fontSize = 20.sp), color = MaterialTheme.colorScheme.onBackground)
            }
        }
    }
}

@Composable
private fun Stepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton(onClick = onMinus) { Icon(Icons.Filled.Remove, contentDescription = "Decrease", modifier = Modifier.size(18.dp)) }
        Text(
            value,
            style = NumberStyle.copy(fontSize = 18.sp),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.width(40.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        StepButton(onClick = onPlus) { Icon(Icons.Filled.Add, contentDescription = "Increase", modifier = Modifier.size(18.dp)) }
    }
}

@Composable
private fun StepButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.material3.IconButton(onClick = onClick, modifier = Modifier.size(34.dp)) { content() }
    }
}
