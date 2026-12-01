package com.nutriobox.dutyallocation.ui.allocate

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clip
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nutriobox.dutyallocation.data.DutyLine
import com.nutriobox.dutyallocation.ui.components.CountPill
import com.nutriobox.dutyallocation.ui.theme.dutyColorsFor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllocateScreen(
    viewModel: AllocateViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Allocate Department", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${state.allocatedCount} of ${state.presentCount} present allocated",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onQueryChange("") }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear")
                            }
                        }
                        if (state.mode == AllocateMode.ALLOCATED) {
                            LineFilter(
                                selected = state.selectedLine,
                                onSelect = viewModel::onLineFilterChange
                            )
                        }
                    }
                },
                placeholder = { Text("Search name or ID") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            )

            ModeToggle(
                mode = state.mode,
                unallocatedCount = state.unallocatedCount,
                allocatedCount = state.allocatedCount,
                onSelect = viewModel::onModeChange
            )

            when {
                state.presentCount == 0 -> Box(
                    Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center
                ) {
                    Text(
                        "No one is punched in yet. Workers appear here when they punch in at the machine.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.mode == AllocateMode.UNALLOCATED) {
                        if (state.unallocated.isEmpty()) {
                            item(key = "empty_unallocated") { EmptyHint("Everyone present has a duty line.") }
                        }
                        items(state.unallocated, key = { it.employee.biometricId }) { row ->
                            WorkerRow(
                                modifier = Modifier.animateItem(),
                                name = row.employee.name,
                                subtitle = "${row.employee.id} · ${row.employee.department}",
                                current = row.dutyLine,
                                onPick = { viewModel.allocate(row.employee.biometricId, it) },
                                onClear = { viewModel.unallocate(row.employee.biometricId) }
                            )
                        }
                    } else {
                        if (state.allocatedByLine.values.all { it.isEmpty() }) {
                            item(key = "empty_allocated") {
                                EmptyHint("No one is allocated yet. Assign workers from the Unallocated tab.")
                            }
                        }
                        state.allocatedByLine.forEach { (line, workers) ->
                            item(key = "hdr_${line.name}") {
                                Spacer(Modifier.height(10.dp))
                                SectionHeader(line.displayName, workers.size, dotColor = dutyColorsFor(line.ordinal).accent)
                            }
                            if (workers.isEmpty()) {
                                item(key = "empty_${line.name}") { EmptyHint("No one present is on ${line.displayName} yet.") }
                            }
                            items(workers, key = { it.employee.biometricId }) { row ->
                                WorkerRow(
                                    modifier = Modifier.animateItem(),
                                    name = row.employee.name,
                                    subtitle = "${row.employee.id} · ${row.employee.department}",
                                    current = row.dutyLine,
                                    onPick = { viewModel.allocate(row.employee.biometricId, it) },
                                    onClear = { viewModel.unallocate(row.employee.biometricId) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Top-level toggle between the Unallocated and Allocated groups. */
@Composable
private fun ModeToggle(
    mode: AllocateMode,
    unallocatedCount: Int,
    allocatedCount: Int,
    onSelect: (AllocateMode) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = mode == AllocateMode.UNALLOCATED,
            onClick = { onSelect(AllocateMode.UNALLOCATED) },
            label = { Text("Unallocated · $unallocatedCount") },
            modifier = Modifier.weight(1f)
        )
        FilterChip(
            selected = mode == AllocateMode.ALLOCATED,
            onClick = { onSelect(AllocateMode.ALLOCATED) },
            label = { Text("Allocated · $allocatedCount") },
            modifier = Modifier.weight(1f)
        )
    }
}

/** Department (duty line) filter, sitting inside the search box on the right. */
@Composable
private fun LineFilter(
    selected: DutyLine?,
    onSelect: (DutyLine?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(end = 6.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { expanded = true }
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            if (selected != null) {
                Text(
                    selected.displayName,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    modifier = Modifier.widthIn(max = 110.dp)
                )
                Spacer(Modifier.size(4.dp))
            }
            Icon(
                Icons.Filled.FilterList,
                contentDescription = "Filter by department",
                tint = if (selected != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 420.dp)
        ) {
            DropdownMenuItem(
                text = { Text("All departments") },
                trailingIcon = { if (selected == null) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                onClick = { onSelect(null); expanded = false }
            )
            HorizontalDivider()
            DutyLine.entries.forEach { line ->
                DropdownMenuItem(
                    text = { Text(line.displayName) },
                    leadingIcon = { Box(Modifier.size(10.dp).background(dutyColorsFor(line.ordinal).accent, CircleShape)) },
                    trailingIcon = { if (selected == line) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = { onSelect(line); expanded = false }
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int, dotColor: Color?) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)) {
        if (dotColor != null) {
            Box(Modifier.size(10.dp).background(dotColor, CircleShape))
            Spacer(Modifier.size(8.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (dotColor == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.size(8.dp))
        CountPill(count = count, container = MaterialTheme.colorScheme.surfaceVariant, content = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyHint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
}

@Composable
private fun WorkerRow(
    modifier: Modifier = Modifier,
    name: String,
    subtitle: String,
    current: DutyLine?,
    onPick: (DutyLine) -> Unit,
    onClear: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.size(8.dp))
            DutyLinePicker(current = current, onPick = onPick, onClear = onClear)
        }
    }
}

@Composable
private fun DutyLinePicker(
    current: DutyLine?,
    onPick: (DutyLine) -> Unit,
    onClear: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        if (current == null) {
            FilledTonalButton(onClick = { expanded = true }, shape = RoundedCornerShape(12.dp)) {
                Text("Assign"); Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
        } else {
            OutlinedButton(onClick = { expanded = true }, shape = RoundedCornerShape(12.dp)) {
                Text(current.displayName, color = dutyColorsFor(current.ordinal).accent, fontWeight = FontWeight.SemiBold)
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DutyLine.entries.forEach { line ->
                DropdownMenuItem(
                    leadingIcon = { Box(Modifier.size(12.dp).background(dutyColorsFor(line.ordinal).accent, CircleShape)) },
                    trailingIcon = { if (line == current) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    text = { Text(line.displayName) },
                    onClick = { onPick(line); expanded = false }
                )
            }
            if (current != null) {
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Unallocate", color = MaterialTheme.colorScheme.error) },
                    onClick = { onClear(); expanded = false }
                )
            }
        }
    }
}
