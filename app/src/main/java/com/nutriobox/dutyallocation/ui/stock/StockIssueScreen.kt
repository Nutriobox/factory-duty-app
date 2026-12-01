package com.nutriobox.dutyallocation.ui.stock

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutriobox.dutyallocation.data.stock.BatchCode
import com.nutriobox.dutyallocation.data.stock.ScanEntry
import com.nutriobox.dutyallocation.data.stock.StockCore
import com.nutriobox.dutyallocation.data.stock.StockEntryKind
import com.nutriobox.dutyallocation.data.stock.StockEntryLine
import com.nutriobox.dutyallocation.data.stock.StockPmr
import com.nutriobox.dutyallocation.data.stock.StockRepository
import com.nutriobox.dutyallocation.ui.theme.Fresh

private data class QtyTarget(val materialCode: String, val materialName: String, val batchCode: String, val uom: String, val pending: Double)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockIssueScreen(repo: StockRepository, operator: String, onBack: () -> Unit) {
    val config by repo.config.collectAsState()
    val rules = StockCore.effectiveRules(config)
    val today = StockCore.today()

    val scope = rememberCoroutineScope()
    var date by remember { mutableStateOf(StockCore.today()) }
    var pmrs by remember { mutableStateOf<List<StockPmr>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(date) { loading = true; pmrs = repo.pendingPmrs(date); loading = false }
    var sel by remember { mutableStateOf<StockPmr?>(null) }
    val scans = remember { mutableStateListOf<ScanEntry>() }
    var expanded by remember { mutableStateOf<String?>(null) }
    var qty by remember { mutableStateOf<QtyTarget?>(null) }
    var result by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var scanText by remember { mutableStateOf("") }

    val batchMap = remember(sel) {
        sel?.items?.map { it.materialCode }?.distinct()?.associateWith { repo.batchCodesFor(it) } ?: emptyMap()
    }
    val views = remember(sel, scans.toList()) {
        sel?.let { StockCore.reorderIssueLines(StockCore.issueLineViews(it.items, scans)) } ?: emptyList()
    }

    fun openQty(materialCode: String, batchCode: String) {
        val s = sel ?: return
        val item = s.items.firstOrNull { it.materialCode == materialCode } ?: return
        val v = views.firstOrNull { it.materialCode == materialCode } ?: return
        qty = QtyTarget(materialCode, item.materialName, batchCode, item.uom, maxOf(0.0, v.pendingQty))
    }
    fun tryIssue(materialCode: String, batch: BatchCode) {
        val check = StockCore.validateIssueScan(batch, batchMap[materialCode] ?: emptyList(), materialCode, today, config, scans)
        if (!check.ok) { error = check.reason; return }
        openQty(materialCode, batch.batchCode)
    }
    fun onScanSubmit(code: String) {
        val norm = code.trim().uppercase()
        if (norm.isEmpty()) return
        for ((mat, lots) in batchMap) {
            val hit = lots.firstOrNull { it.batchCode.uppercase() == norm }
            if (hit != null) { scanText = ""; tryIssue(mat, hit); return }
        }
        error = "Batch \"$code\" is not a stock lot for any pending item on this PMR."
    }
    fun onPost() {
        val s = sel ?: return
        val byBatch = LinkedHashMap<String, StockEntryLine>()
        for (sc in scans) {
            val item = s.items.first { it.materialCode == sc.materialCode }
            val key = "${sc.materialCode}:${sc.batchCode}"
            val cur = byBatch[key]
            byBatch[key] = StockEntryLine(sc.materialCode, item.materialName, sc.batchCode, (cur?.qty ?: 0.0) + sc.qty, item.uom)
        }
        val entry = repo.post(
            kind = StockEntryKind.ISSUE, bomCode = s.bomCode, batchNo = s.batchNo, jobName = s.jobName,
            date = s.productionDate, pmrNo = s.pmrNo, lines = byBatch.values.toList(), createdBy = operator,
        )
        result = entry.challanNo
        scope.launch { pmrs = repo.pendingPmrs(date) }
    }

    if (error != null) {
        AlertDialog(
            onDismissRequest = { error = null },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } },
            title = { Text("Blocked by validation") },
            text = { Text(error!!) },
        )
    }
    qty?.let { t ->
        var txt by remember(t) { mutableStateOf(if (t.pending > 0) fmtQty(t.pending) else "") }
        AlertDialog(
            onDismissRequest = { qty = null },
            confirmButton = {
                TextButton(onClick = {
                    val q = txt.replace(',', '.').toDoubleOrNull()
                    if (q != null && q > 0) { scans.add(ScanEntry(t.materialCode, t.batchCode, q, System.currentTimeMillis())); qty = null }
                }) { Text("Add scan") }
            },
            dismissButton = { TextButton(onClick = { qty = null }) { Text("Cancel") } },
            title = { Text(t.materialName) },
            text = {
                Column {
                    Text("Batch ${t.batchCode} · pending ${fmtQty(t.pending)} ${t.uom}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = txt, onValueChange = { txt = it }, singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Decimal), label = { Text("Quantity") })
                }
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    if (sel == null) Text("Pending PMRs")
                    else Column {
                        Text(sel!!.bomName, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text("${sel!!.pmrNo} · Batch ${sel!!.batchNo}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (sel == null || result != null) onBack() else { sel = null } }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            when {
                result != null -> ResultSticker("STOCK ISSUE · CHALLAN", result!!, sel!!.bomName, "${sel!!.pmrNo} · Batch ${sel!!.batchNo}",
                    scans.map { "${it.batchCode} — ${fmtQty(it.qty)}" }) {
                    sel = null; result = null; scans.clear(); scope.launch { pmrs = repo.pendingPmrs(date) }
                }
                sel == null -> {
                    ValidationChip(rules); Spacer(Modifier.height(8.dp))
                    // Production-date filter — the Process Flow Report feeds pending PMRs by date.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { date = StockCore.addDays(date, -1) }) { Icon(Icons.Filled.ChevronLeft, "Previous day") }
                        Text(date.split("-").reversed().joinToString("/"), Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { date = StockCore.addDays(date, 1) }) { Icon(Icons.Filled.ChevronRight, "Next day") }
                        TextButton(onClick = { date = StockCore.today() }) { Text("Today") }
                    }
                    if (loading) Text("Loading…", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 24.dp))
                    else if (pmrs.isEmpty()) Text("No pending PMRs for this date.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 24.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(pmrs, key = { "${it.bomCode}#${it.batchNo}" }) { p ->
                            Card(onClick = { sel = p; scans.clear(); expanded = null }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(14.dp)) {
                                    Text(p.bomName, fontWeight = FontWeight.Bold)
                                    Text("${p.pmrNo} · Batch ${p.batchNo} · ${p.items.size} items", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                else -> {
                    ValidationChip(rules)
                    Spacer(Modifier.height(8.dp))
                    HeaderRow()
                    LazyColumn(Modifier.weight(1f)) {
                        items(views, key = { it.materialCode }) { v ->
                            val all = batchMap[v.materialCode] ?: emptyList()
                            val usable = StockCore.issuableBatches(all, v.materialCode, today, config)
                            val blocked = if (rules.nearExpiry) all.filter { StockCore.isNearExpiry(it.expiry, today, rules.days) } else emptyList()
                            val allowed = StockCore.nextAllowedBatch(all, v.materialCode, today, config, scans)
                            val isOpen = expanded == v.materialCode
                            Column {
                                Row(
                                    Modifier.fillMaxWidth().clickable { expanded = if (isOpen) null else v.materialCode }.padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(v.materialName, fontWeight = FontWeight.SemiBold)
                                        Text("${usable.size} issuable" + (if (blocked.isNotEmpty()) " · ${blocked.size} blocked" else "") + (if (isOpen) " ▾" else " ▸"),
                                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    NumCell("${fmtQty(v.pmrQty)}")
                                    NumCell(fmtQty(v.scannedQty), if (v.scannedQty > 0) Fresh else MaterialTheme.colorScheme.onSurfaceVariant)
                                    NumCell(fmtQty(v.pendingQty), if (v.pendingQty < 0) ExcessAmber else if (v.pendingQty <= 0.0) Fresh else PendingRed, bold = true)
                                }
                                if (isOpen) {
                                    (usable + blocked).forEach { b ->
                                        val isBlocked = blocked.contains(b)
                                        val isLocked = !isBlocked && rules.fifo && allowed != null && b.batchCode != allowed
                                        val disabled = isBlocked || isLocked
                                        Row(
                                            Modifier.fillMaxWidth().clickable(enabled = !disabled) { tryIssue(v.materialCode, b) }.padding(vertical = 8.dp, horizontal = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(Modifier.width(110.dp)) {
                                                Text(b.batchCode, fontWeight = FontWeight.Bold, color = if (isBlocked) PendingRed else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodySmall)
                                                Text("recv ${b.receivedAt}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Text("exp ${b.expiry}", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text("${fmtQty(b.availableQty)} ${b.uom}", style = MaterialTheme.typography.labelSmall)
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                if (isBlocked) "⛔ expiry" else if (isLocked) "🔒 FIFO" else "+ issue",
                                                color = if (isBlocked) PendingRed else if (isLocked) MaterialTheme.colorScheme.onSurfaceVariant else Fresh,
                                                fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = scanText, onValueChange = { scanText = it }, modifier = Modifier.weight(1f), singleLine = true,
                            label = { Text("Scan / enter batch code") }, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Characters),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onScanSubmit(scanText) }),
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = { onScanSubmit(scanText) }) { Text("Add") }
                    }
                    val canPost = StockCore.canPostIssue(views)
                    Button(onClick = { onPost() }, enabled = canPost, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                        Text(if (canPost) "Post → Challan" else "Pending ${views.count { it.pendingQty > 0 }}")
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderRow() {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text("Item", Modifier.weight(1f), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
        NumCell("PMR", bold = true); NumCell("Scan", bold = true); NumCell("Pend", bold = true)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NumCell(text: String, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface, bold: Boolean = false) {
    Text(text, Modifier.width(62.dp), color = color, textAlign = TextAlign.End, fontSize = 13.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
}

@Composable
fun ResultSticker(tag: String, challanNo: String, job: String, sub: String, lines: List<String>, onAgain: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tag, color = Fresh, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                Text(challanNo, fontWeight = FontWeight.Bold, fontSize = 30.sp)
                Text(job, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = onAgain, modifier = Modifier.fillMaxWidth()) { Text("Done") }
    }
}
