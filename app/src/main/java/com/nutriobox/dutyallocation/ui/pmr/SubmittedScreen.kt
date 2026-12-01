package com.nutriobox.dutyallocation.ui.pmr

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutriobox.dutyallocation.data.pmr.PmrRepository
import com.nutriobox.dutyallocation.data.pmr.ProductionSubmission
import com.nutriobox.dutyallocation.ui.theme.Chilli
import com.nutriobox.dutyallocation.ui.theme.Fresh
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubmittedScreen(repo: PmrRepository, onBack: () -> Unit) {
    var items by remember { mutableStateOf<List<ProductionSubmission>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    val expanded = remember { mutableStateMapOf<Int, Boolean>() }
    var tick by remember { mutableStateOf(0) }

    LaunchedEffect(tick) { if (tick == 0) loading = true; items = repo.getSubmitted(); loading = false }
    // Auto-refresh every 5 s while anything is still queued / processing.
    val busy = items.any { it.status == "processing" || it.status == "queued" }
    LaunchedEffect(busy) { while (busy) { delay(5000); tick++ } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Submitted") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Fresh) }
            } else if (items.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("Nothing submitted yet. Plan a production day and submit it.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(items, key = { it.id }) { item ->
                        val open = expanded[item.id] == true
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.fillMaxWidth().clickable { expanded[item.id] = !open }.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(item.groupName, fontWeight = FontWeight.Bold)
                                        Text("Jobs ${item.postedJobs}/${item.jobs.size} · PMRs ${item.postedPmrs}/${item.pmrs.size} posted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (!item.note.isNullOrBlank() && !item.note.startsWith("progress:")) Text(item.note, style = MaterialTheme.typography.labelSmall, color = Chilli)
                                    }
                                    StatusPill(item.status)
                                }
                                if (open) {
                                    Spacer(Modifier.height(8.dp))
                                    item.jobs.forEach { j ->
                                        val batches = item.pmrs.filter { it.jobBomCode == j.bomCode }.sortedBy { it.batchNo }
                                        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                            Text(j.docName + if (j.isPack) "  · pack" else "", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                            Text(if (j.jobNo != null) "Job No: ${j.jobNo}" else "Job No: — (pending)", style = MaterialTheme.typography.labelSmall, color = Fresh)
                                            batches.forEach { p ->
                                                Row(Modifier.fillMaxWidth().padding(top = 3.dp)) {
                                                    Text("Batch ${p.batchNo}", Modifier.width(74.dp), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                                    Text(p.pmrNo ?: "—", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Text("${p.materials} mats", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(status: String) {
    val color = when (status) {
        "posted" -> Fresh
        "error" -> Chilli
        "processing" -> Color(0xFFE8793C)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(Modifier.background(color.copy(alpha = 0.14f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp)) {
        Text(status.uppercase(), color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
    }
}
