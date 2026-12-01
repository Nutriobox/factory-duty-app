package com.nutriobox.dutyallocation.ui.stock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutriobox.dutyallocation.data.stock.StockCore
import com.nutriobox.dutyallocation.data.stock.StockEntryKind
import com.nutriobox.dutyallocation.data.stock.StockEntryLine
import com.nutriobox.dutyallocation.data.stock.StockRepository
import com.nutriobox.dutyallocation.data.stock.WipBatch
import com.nutriobox.dutyallocation.ui.theme.Fresh

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WipScreen(repo: StockRepository, operator: String, onBack: () -> Unit) {
    var batches by remember { mutableStateOf(repo.pendingWip()) }
    var sel by remember { mutableStateOf<WipBatch?>(null) }
    var punchText by remember(sel) { mutableStateOf(sel?.let { fmtQty(it.idealWipQty) } ?: "") }
    var result by remember { mutableStateOf<Pair<String, Double>?>(null) }

    val punched = punchText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val variance = sel?.let { StockCore.wipVariance(it.idealWipQty, punched) } ?: 0.0

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    if (sel == null) Text("WIP Punch")
                    else Column {
                        Text(sel!!.bomName, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text("Batch ${sel!!.batchNo} · ${sel!!.batchCode}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (sel == null || result != null) onBack() else sel = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            when {
                result != null -> {
                    val v = StockCore.wipVariance(sel!!.idealWipQty, result!!.second)
                    ResultSticker(
                        "WIP ENTRY · CHALLAN", result!!.first, sel!!.bomName, "Batch ${sel!!.batchNo} · ${sel!!.batchCode}",
                        listOf(
                            "Ideal ${fmtQty(sel!!.idealWipQty)} ${sel!!.uom} · Punched ${fmtQty(result!!.second)} ${sel!!.uom}",
                            if (v == 0.0) "On target" else if (v < 0) "${fmtQty(v)} pending" else "+${fmtQty(v)} excess",
                        ),
                    ) { sel = null; result = null; batches = repo.pendingWip() }
                }
                sel == null -> {
                    if (batches.isEmpty()) Text("No batches awaiting a WIP punch ✅", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 32.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)) {
                        items(batches, key = { "${it.bomCode}#${it.batchNo}" }) { b ->
                            Card(onClick = { sel = b; result = null }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(14.dp)) {
                                    Text(b.bomName, fontWeight = FontWeight.Bold)
                                    Text("Batch ${b.batchNo} · ${b.batchCode} · ideal ${fmtQty(b.idealWipQty)} ${b.uom}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                else -> {
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Stat("Ideal WIP", fmtQty(sel!!.idealWipQty), sel!!.uom, Modifier.weight(1f))
                        Stat("Punched", fmtQty(punched), sel!!.uom, Modifier.weight(1f), Fresh)
                        Stat(if (variance < 0) "Pending" else if (variance > 0) "Excess" else "Variance",
                            (if (variance > 0) "+" else "") + fmtQty(variance), sel!!.uom, Modifier.weight(1f),
                            if (variance < 0) PendingRed else if (variance > 0) ExcessAmber else Fresh)
                    }
                    Spacer(Modifier.height(18.dp))
                    OutlinedTextField(value = punchText, onValueChange = { punchText = it }, label = { Text("Punch WIP quantity") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    Text("−ve pending means short of ideal; +ve means excess output.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = {
                            val s = sel!!
                            val entry = repo.post(
                                kind = StockEntryKind.WIP, bomCode = s.bomCode, batchNo = s.batchNo, jobName = s.jobName,
                                date = s.productionDate, idealWipQty = s.idealWipQty, punchedQty = punched,
                                lines = listOf(StockEntryLine(batchCode = s.batchCode, qty = punched, uom = s.uom)), createdBy = operator,
                            )
                            result = entry.challanNo to punched
                        },
                        enabled = punched > 0, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    ) { Text("Post → Challan") }
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, uom: String, modifier: Modifier = Modifier, valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = valueColor)
            Text(uom, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
