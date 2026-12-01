package com.nutriobox.dutyallocation.ui.stock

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutriobox.dutyallocation.data.stock.StockRepository
import com.nutriobox.dutyallocation.data.stock.ValidationConfig
import com.nutriobox.dutyallocation.ui.theme.Danger

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ValidationSettingsScreen(repo: StockRepository, isAdmin: Boolean, onBack: () -> Unit) {
    val saved by repo.config.collectAsState()
    var cfg by remember(saved) { mutableStateOf(saved) }
    var dirty by remember { mutableStateOf(false) }
    fun patch(n: ValidationConfig) { cfg = n; dirty = true }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Validation Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        if (!isAdmin) {
            Column(Modifier.fillMaxSize().padding(padding).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(40.dp))
                Text("Restricted", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                Text("Validation settings are for authorised users only.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState())) {
            Text("STOCK ISSUE VALIDATIONS", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(horizontal = 14.dp)) {
                    ToggleRow("Validations master switch", "Turn all rules below on or off at once.", cfg.masterOn) { patch(cfg.copy(masterOn = it)) }
                    Divider()
                    ToggleRow("Enforce FIFO", "Issue the oldest-received lot first; block out-of-order scans.", cfg.enforceFifo, cfg.masterOn) { patch(cfg.copy(enforceFifo = it)) }
                    Divider()
                    ToggleRow("Block near-expiry stock", "Refuse to register a lot close to its expiry date.", cfg.blockNearExpiry, cfg.masterOn) { patch(cfg.copy(blockNearExpiry = it)) }
                    Divider()
                    val daysOn = cfg.masterOn && cfg.blockNearExpiry
                    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Expiry safety margin", fontWeight = FontWeight.SemiBold, color = if (daysOn) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("A lot needs at least this many days of shelf life.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(onClick = { if (cfg.nearExpiryDays > 0) patch(cfg.copy(nearExpiryDays = cfg.nearExpiryDays - 1)) }, enabled = daysOn && cfg.nearExpiryDays > 0) { Text("−") }
                        Text("${cfg.nearExpiryDays}d", Modifier.width(44.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontWeight = FontWeight.Bold)
                        OutlinedButton(onClick = { patch(cfg.copy(nearExpiryDays = cfg.nearExpiryDays + 1)) }, enabled = daysOn) { Text("+") }
                    }
                }
            }
            if (!cfg.masterOn) {
                Spacer(Modifier.height(10.dp))
                Text("⚠︎ Master switch is OFF — no validations are enforced.", color = Danger, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(20.dp))
            Button(onClick = { repo.setConfig(cfg); dirty = false }, enabled = dirty, modifier = Modifier.fillMaxWidth()) {
                Text(if (dirty) "Save changes" else "Saved")
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, hint: String, value: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(hint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = value, onCheckedChange = onChange, enabled = enabled)
    }
}
