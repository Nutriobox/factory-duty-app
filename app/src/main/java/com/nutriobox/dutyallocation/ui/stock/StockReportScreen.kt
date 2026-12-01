package com.nutriobox.dutyallocation.ui.stock

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nutriobox.dutyallocation.data.stock.StockCore
import com.nutriobox.dutyallocation.data.stock.StockRepository
import com.nutriobox.dutyallocation.ui.theme.Fresh

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockReportScreen(repo: StockRepository, onBack: () -> Unit) {
    var date by remember { mutableStateOf(StockCore.today()) }
    val rows = remember(date) { StockCore.reportRows(repo.reportFor(date), date) }
    val ddmmyyyy = date.split("-").reversed().joinToString("/")

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Stock Report") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { date = StockCore.addDays(date, -1) }) { Icon(Icons.Filled.ChevronLeft, "Previous day") }
                Text(ddmmyyyy, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { date = StockCore.addDays(date, 1) }) { Icon(Icons.Filled.ChevronRight, "Next day") }
                TextButton(onClick = { date = StockCore.today() }) { Text("Today") }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                Column {
                    Row(Modifier.padding(vertical = 8.dp)) {
                        H("Job Name", 150); H("Batch", 50); H("Ideal", 70); H("Punched", 70); H("Pending", 70); H("Challan", 92)
                    }
                    Divider()
                    if (rows.isEmpty()) {
                        Text("No stock entries posted on $ddmmyyyy.", Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            rows.forEach { r ->
                                Row(Modifier.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.width(150.dp)) {
                                        Text(r.jobName.replace(Regex(" \\d{2}-\\d{2}-\\d{4}.*$"), ""), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                        Text(r.kind.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    C("${r.batchNo}", 50)
                                    C(fmtQty(r.idealWipQty), 70)
                                    C(fmtQty(r.punchedQty), 70, Fresh, true)
                                    C(fmtQty(r.pendingQty), 70, if (r.pendingQty > 0) PendingRed else if (r.pendingQty < 0) ExcessAmber else Fresh, true)
                                    C(r.challanNo, 92)
                                }
                                Divider()
                            }
                            val ti = rows.sumOf { it.idealWipQty }; val tp = rows.sumOf { it.punchedQty }; val tpe = rows.sumOf { it.pendingQty }
                            Row(Modifier.padding(vertical = 10.dp)) {
                                Text("Total · ${rows.size}", Modifier.width(150.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                C("", 50); C(fmtQty(ti), 70, bold = true); C(fmtQty(tp), 70, bold = true); C(fmtQty(tpe), 70, bold = true); C("", 92)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun H(text: String, w: Int) = Text(text, Modifier.width(w.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)

@Composable
private fun C(text: String, w: Int, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface, bold: Boolean = false) =
    Text(text, Modifier.width(w.dp), color = color, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, style = MaterialTheme.typography.bodySmall)
