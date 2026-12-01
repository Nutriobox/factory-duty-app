package com.nutriobox.dutyallocation.ui.pmr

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
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.nutriobox.dutyallocation.data.pmr.Bom
import com.nutriobox.dutyallocation.data.pmr.JobRow
import com.nutriobox.dutyallocation.data.pmr.PmrRepository
import com.nutriobox.dutyallocation.data.pmr.PmrVoucher
import com.nutriobox.dutyallocation.data.pmr.PmrVoucher.fmtQty
import com.nutriobox.dutyallocation.ui.theme.Chilli
import com.nutriobox.dutyallocation.ui.theme.Fresh
import kotlinx.coroutines.launch
import java.time.LocalDate

private fun tomorrow() = LocalDate.now().plusDays(1).toString()
private fun r3(x: Double) = Math.round(x * 1000.0) / 1000.0

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanScreen(repo: PmrRepository, operator: String, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var date by remember { mutableStateOf(tomorrow()) }
    var boms by remember { mutableStateOf<List<Bom>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { loading = true; boms = repo.getBoms(); loading = false }
    val byCode = remember(boms) { boms.associateBy { it.bomCode } }
    val rows = remember { mutableStateListOf<JobRow>() }
    val display = remember(rows.toList(), byCode) { PmrVoucher.expandSecondaryRows(rows, byCode) }
    var pickerOpen by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun setBatches(code: String, b: Double) { val i = rows.indexOfFirst { it.bomCode == code }; if (i >= 0 && b > 0) rows[i] = rows[i].copy(batches = r3(b)) }
    fun toggleSec(code: String) {
        val i = rows.indexOfFirst { it.bomCode == code }; if (i < 0) return
        val row = rows[i]; val bom = byCode[code]
        if (!row.secondaryPackaging && bom?.hasSecondaryPackaging != true) { error = "This product has no secondary-pack BOM linked in PACT."; return }
        rows[i] = row.copy(secondaryPackaging = !row.secondaryPackaging)
    }
    fun submit() {
        if (rows.isEmpty()) { error = "Add at least one product."; return }
        busy = true
        scope.launch {
            val (jobs, pmrs) = PmrVoucher.buildVouchers(date, rows.toList(), byCode)
            val res = repo.submit(date, operator, jobs, pmrs, PmrVoucher.dedupeKey(date, rows.toList()))
            busy = false
            if (!res.ok) error = res.error ?: "Submit failed" else { result = Triple(res.id, res.jobs, res.pmrs); rows.clear() }
        }
    }

    error?.let { msg ->
        AlertDialog(onDismissRequest = { error = null }, confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } }, text = { Text(msg) })
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Plan Production") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            if (result != null) {
                Column(Modifier.fillMaxWidth().padding(top = 24.dp)) {
                    Card(colors = CardDefaults.cardColors(containerColor = Fresh.copy(alpha = 0.10f))) {
                        Column(Modifier.padding(18.dp)) {
                            Text("✅ Queued for PACT", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text("#${result!!.first} — ${result!!.second} job(s), ${result!!.third} PMR(s). The PACT worker will post them and fill the voucher numbers.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { result = null }, modifier = Modifier.fillMaxWidth()) { Text("Plan another") }
                }
                return@Column
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { date = LocalDate.parse(date).minusDays(1).toString() }) { Icon(Icons.Filled.ChevronLeft, "Previous day") }
                Text(date.split("-").reversed().joinToString("-"), Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { date = LocalDate.parse(date).plusDays(1).toString() }) { Icon(Icons.Filled.ChevronRight, "Next day") }
                TextButton(onClick = { date = tomorrow() }) { Text("Tomorrow") }
            }
            Text(if (loading) "Loading BOMs…" else "${boms.size} BOMs", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { pickerOpen = true }, enabled = !loading, modifier = Modifier.fillMaxWidth()) { Text("+ Add product (BOM)") }
            Spacer(Modifier.height(10.dp))

            if (display.isEmpty()) {
                Text("No products yet. Tap “Add product”.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp))
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(display, key = { it.bomCode }) { r ->
                    val auto = r.autoFromSecondaryOf != null
                    val bc = PmrVoucher.batchCount(r.batches)
                    Card(colors = CardDefaults.cardColors(containerColor = if (auto) Chilli.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(r.bomName, fontWeight = FontWeight.SemiBold)
                                    Text(r.bomCode + if (auto) "  · AUTO PACK" else "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (!auto) IconButton(onClick = { rows.removeAll { it.bomCode == r.bomCode } }) { Icon(Icons.Filled.Close, "Remove", tint = Chilli) }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val s1 = if (auto) r.stage1Qty else r.stage1Qty * bc
                                val s2 = if (auto) r.stage2Qty else r.stage2Qty * bc
                                Column(Modifier.weight(1f)) {
                                    Text("S1  ${fmtQty(s1)} ${r.stage1Uom}", style = MaterialTheme.typography.bodySmall)
                                    Text(if (r.stage2Qty > 0) "S2  ${fmtQty(s2)} ${r.stage2Uom}" else "S2  —", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (!auto) {
                                    val bom = byCode[r.bomCode]
                                    if (bom?.hasSecondaryPackaging == true) {
                                        TextButton(onClick = { toggleSec(r.bomCode) }) { Text(if (r.secondaryPackaging) "Pack: YES" else "Pack: NO", color = if (r.secondaryPackaging) Fresh else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold) }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedButton(onClick = { if (bc > 1) setBatches(r.bomCode, bc - 1) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp), modifier = Modifier.width(40.dp)) { Text("−") }
                                        Text(fmtQty(bc), Modifier.width(36.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                                        OutlinedButton(onClick = { setBatches(r.bomCode, bc + 1) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp), modifier = Modifier.width(40.dp)) { Text("+") }
                                    }
                                } else {
                                    Text("${fmtQty(bc)} batch", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            if (rows.isNotEmpty()) {
                val totalPmrs = display.sumOf { PmrVoucher.pmrCount(it.batches) }
                Text("Will create ${display.size} job(s) and $totalPmrs PMR(s).", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(vertical = 6.dp))
                Button(onClick = { submit() }, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) { Text(if (busy) "Submitting…" else "Submit to PACT") }
            }
        }
    }

    if (pickerOpen) {
        Dialog(onDismissRequest = { pickerOpen = false; search = "" }) {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background)) {
                Column(Modifier.fillMaxWidth().padding(14.dp).height(520.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Select product", Modifier.weight(1f), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { pickerOpen = false; search = "" }) { Text("Done") }
                    }
                    OutlinedTextField(value = search, onValueChange = { search = it }, singleLine = true, label = { Text("Search name or BOM code") }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    val filtered = boms.filter { it.name.contains(search, true) || it.bomCode.contains(search, true) }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered, key = { it.bomCode }) { b ->
                            val added = rows.any { it.bomCode == b.bomCode }
                            Row(
                                Modifier.fillMaxWidth().clickable(enabled = !added) { rows.add(PmrVoucher.rowFromBom(b)); pickerOpen = false; search = "" }.padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(b.name, fontWeight = FontWeight.SemiBold, color = if (added) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                                    Text("${b.bomCode} · S1:${b.stage1.size} S2:${b.stage2.size}${if (b.hasSecondaryPackaging) " · sec-pack" else ""}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(if (added) "✓" else "+", color = Fresh, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
