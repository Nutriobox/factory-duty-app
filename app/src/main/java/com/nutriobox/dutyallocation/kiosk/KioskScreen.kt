package com.nutriobox.dutyallocation.kiosk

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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nutriobox.dutyallocation.ui.breaks.ClockSecFmt
import com.nutriobox.dutyallocation.ui.breaks.clock
import com.nutriobox.dutyallocation.ui.breaks.minutesLabel
import com.nutriobox.dutyallocation.ui.breaks.mmss
import com.nutriobox.dutyallocation.ui.breaks.secondsBetween
import com.nutriobox.dutyallocation.ui.theme.Fresh
import com.nutriobox.dutyallocation.ui.theme.NumberStyle
import com.nutriobox.dutyallocation.ui.theme.dutyColorsFor

@Composable
fun KioskScreen(viewModel: KioskViewModel) {
    val entries by viewModel.onBreak.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(24.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Washroom Monitor", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "${entries.size} on break",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(now.format(ClockSecFmt), style = NumberStyle.copy(fontSize = 34.sp), color = MaterialTheme.colorScheme.onBackground)
            }
            Spacer(Modifier.height(20.dp))

            if (entries.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No one is on a break right now.",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(entries, key = { it.employee.biometricId }) { entry ->
                        BreakCard(entry = entry, elapsedSeconds = secondsBetween(entry.start, now))
                    }
                }
            }
        }
    }
}

@Composable
private fun BreakCard(entry: KioskEntry, elapsedSeconds: Int) {
    val over = elapsedSeconds > entry.allocatedMins * 60
    val accent = dutyColorsFor(entry.type.ordinal).accent

    val container = if (over) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface
    val onContainer = if (over) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
    val timerColor = if (over) MaterialTheme.colorScheme.onErrorContainer else Fresh

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = container, contentColor = onContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = if (over) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                entry.employee.name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TypeChip(label = entry.type.label, accent = if (over) onContainer else accent)
                Spacer(Modifier.width(10.dp))
                Text(
                    "since ${entry.start.clock()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (over) onContainer else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(mmss(elapsedSeconds), style = NumberStyle.copy(fontSize = 52.sp), color = timerColor)
            Text(
                if (over) "OVER · allowed ${minutesLabel(entry.allocatedMins)}" else "of ${minutesLabel(entry.allocatedMins)}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (over) FontWeight.Bold else FontWeight.Normal,
                color = if (over) onContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TypeChip(label: String, accent: Color) {
    Box(
        modifier = Modifier
            .background(accent.copy(alpha = 0.16f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = accent, fontWeight = FontWeight.Bold)
    }
}
