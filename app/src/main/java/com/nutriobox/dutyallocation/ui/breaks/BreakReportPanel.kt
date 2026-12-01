package com.nutriobox.dutyallocation.ui.breaks

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.nutriobox.dutyallocation.data.breaks.BreakRecord
import com.nutriobox.dutyallocation.ui.theme.Fresh
import com.nutriobox.dutyallocation.ui.theme.NumberStyle
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DateFmt = DateTimeFormatter.ofPattern("d MMM", Locale.US)

// Fixed column widths (dp) for the horizontally scrollable table.
private const val W_WHEN = 116
private const val W_NAME = 140
private const val W_DEPT = 150
private const val W_TYPE = 92
private const val W_START = 82
private const val W_END = 82
private const val W_TOTAL = 74
private const val W_ALLOC = 84
private const val W_DEV = 96
private const val W_MIS = 84

@Composable
fun BreakReportPanel(viewModel: BreakViewModel) {
    val records by viewModel.reportRecords.collectAsStateWithLifecycle()
    val mispunches = records.count { it.mispunch }
    val over = records.count { it.deviationMins > 0 }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard("Breaks", records.size.toString(), Modifier.weight(1f))
            StatCard("Over limit", over.toString(), Modifier.weight(1f), accent = MaterialTheme.colorScheme.error)
            StatCard("Mispunch", mispunches.toString(), Modifier.weight(1f), accent = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Today",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))

        val hScroll = rememberScrollState()
        val vScroll = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(vScroll)
                .horizontalScroll(hScroll)
        ) {
            HeaderRow()
            records.forEachIndexed { i, r ->
                RecordRow(r, zebra = i % 2 == 1)
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier, accent: Color? = null) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Text(value, style = NumberStyle.copy(fontSize = 26.sp), color = accent ?: MaterialTheme.colorScheme.onBackground)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HeaderRow() {
    Row(
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .height(44.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HeaderCell("Date & Time", W_WHEN)
        HeaderCell("Name", W_NAME)
        HeaderCell("Department", W_DEPT)
        HeaderCell("Break", W_TYPE)
        HeaderCell("Start", W_START)
        HeaderCell("End", W_END)
        HeaderCell("Total", W_TOTAL)
        HeaderCell("Allocated", W_ALLOC)
        HeaderCell("Deviation", W_DEV)
        HeaderCell("Mispunch", W_MIS)
    }
}

@Composable
private fun RecordRow(r: BreakRecord, zebra: Boolean) {
    val devColor = when {
        r.deviationMins > 0 -> MaterialTheme.colorScheme.error
        r.deviationMins < 0 -> Fresh
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .background(if (zebra) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f) else Color.Transparent)
            .height(52.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Cell(W_WHEN) {
            Column {
                Text(r.date.format(DateFmt), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                Text(r.punchTime.clock(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TextCell(r.name, W_NAME, weight = FontWeight.Medium)
        TextCell(r.department, W_DEPT)
        TextCell(r.type.label, W_TYPE)
        TextCell(r.start.clock(), W_START)
        TextCell(r.end.clock(), W_END)
        TextCell(minutesLabel(r.totalMins), W_TOTAL)
        TextCell(minutesLabel(r.allocatedMins), W_ALLOC)
        Cell(W_DEV) {
            Text(deviationLabel(r.deviationMins), style = MaterialTheme.typography.bodySmall, color = devColor, fontWeight = FontWeight.SemiBold)
        }
        Cell(W_MIS) {
            if (r.mispunch) {
                Box(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text("Yes", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.Bold)
                }
            } else {
                Text("No", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun HeaderCell(text: String, width: Int) {
    Box(modifier = Modifier.width(width.dp).padding(horizontal = 10.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun Cell(width: Int, content: @Composable () -> Unit) {
    Box(modifier = Modifier.width(width.dp).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
        content()
    }
}

@Composable
private fun TextCell(text: String, width: Int, weight: FontWeight = FontWeight.Normal) {
    Cell(width) {
        Text(text, style = MaterialTheme.typography.bodySmall, fontWeight = weight)
    }
}
