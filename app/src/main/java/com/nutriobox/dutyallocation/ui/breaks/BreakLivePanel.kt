package com.nutriobox.dutyallocation.ui.breaks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nutriobox.dutyallocation.data.breaks.WorkerBreak
import com.nutriobox.dutyallocation.ui.components.PressableCard
import com.nutriobox.dutyallocation.ui.theme.Fresh
import com.nutriobox.dutyallocation.ui.theme.NumberStyle
import com.nutriobox.dutyallocation.ui.theme.dutyColorsFor
import java.time.LocalTime

@Composable
fun BreakLivePanel(viewModel: BreakViewModel) {
    val state by viewModel.liveState.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<LiveWorker?>(null) }

    if (state.byDepartment.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                "No one is on duty yet.\nAllocate workers to a duty line in Duty Allocation, and anyone present will appear here.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        state.onDuty.toString(),
                        style = NumberStyle.copy(fontSize = 40.sp),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "on duty · ${state.onBreak} on break now",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
            }

            state.byDepartment.forEach { (line, workers) ->
                item(key = "h_${line.name}") {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(dutyColorsFor(line.ordinal).accent, RoundedCornerShape(50))
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(line.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Text("${workers.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(workers, key = { it.employee.biometricId }) { w ->
                    WorkerRow(worker = w, onClick = { selected = w })
                }
            }
        }
    }

    selected?.let { worker ->
        WorkerBreakSheet(
            worker = worker,
            breaks = viewModel.breaksFor(worker.employee.biometricId),
            now = now,
            onDismiss = { selected = null }
        )
    }
}

@Composable
private fun WorkerRow(worker: LiveWorker, onClick: () -> Unit) {
    val accent = dutyColorsFor(worker.dutyLine.ordinal).accent
    PressableCard(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.width(5.dp).fillMaxHeight().background(accent))
            Column(modifier = Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(worker.employee.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    worker.dutyLine.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (worker.onBreak) {
                Box(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(50))
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text("On break", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(10.dp))
            }
            CountBadge(worker.breakCount)
            Spacer(Modifier.width(14.dp))
        }
    }
}

@Composable
private fun CountBadge(count: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(count.toString(), style = NumberStyle.copy(fontSize = 20.sp), color = MaterialTheme.colorScheme.onBackground)
        Text("breaks", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkerBreakSheet(
    worker: LiveWorker,
    breaks: List<WorkerBreak>,
    now: LocalTime,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
            Text(worker.employee.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "${worker.dutyLine.displayName} · ${worker.employee.id}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(breaks.size.toString(), style = NumberStyle.copy(fontSize = 34.sp), color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.width(8.dp))
                Text("breaks today", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
            }
            Spacer(Modifier.height(14.dp))
            if (breaks.isEmpty()) {
                Text("No breaks taken yet today.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                breaks.forEach { b ->
                    BreakLine(b, now)
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun BreakLine(b: WorkerBreak, now: LocalTime) {
    val accent = dutyColorsFor(b.type.ordinal).accent
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .background(accent.copy(alpha = 0.16f), RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 3.dp)
        ) {
            Text(b.type.label, style = MaterialTheme.typography.labelMedium, color = accent, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                if (b.ongoing) "${b.start.clock()} · ongoing" else "${b.start.clock()} – ${b.end!!.clock()}",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "allowed ${minutesLabel(b.allocatedMins)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (b.mispunch) {
            Box(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text("Mispunch", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
            }
            Spacer(Modifier.width(8.dp))
        }
        BreakDurationLabel(b, now)
    }
}

@Composable
private fun BreakDurationLabel(b: WorkerBreak, now: LocalTime) {
    if (b.ongoing) {
        val secs = secondsBetween(b.start, now)
        val over = secs > b.allocatedMins * 60
        Text(
            mmss(secs),
            style = NumberStyle.copy(fontSize = 16.sp),
            color = if (over) MaterialTheme.colorScheme.error else Fresh
        )
    } else {
        val dev = b.deviationMins ?: 0
        val color = when {
            dev > 0 -> MaterialTheme.colorScheme.error
            dev < 0 -> Fresh
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(minutesLabel(b.totalMins ?: 0), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(deviationLabel(dev), style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}
