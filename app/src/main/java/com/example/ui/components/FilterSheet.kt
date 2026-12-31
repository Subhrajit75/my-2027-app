package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.SortOption
import com.example.data.model.TaskFilterState
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterSheet(
    filter: TaskFilterState,
    userSubjects: List<String>,
    onUpdate: ((TaskFilterState) -> TaskFilterState) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Filter & Sort", style = MaterialTheme.typography.headlineMedium)
                TextButton(onClick = onClear) {
                    Text("Reset")
                }
            }

            Text("Sort by", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SortOption.entries.forEach { option ->
                    FilterChip(
                        selected = filter.sortOption == option,
                        onClick = { onUpdate { it.copy(sortOption = option) } },
                        label = { Text(option.label) }
                    )
                }
            }

            Text("Status", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filter.status == null,
                    onClick = { onUpdate { it.copy(status = null) } },
                    label = { Text("All") }
                )
                TaskStatus.entries.forEach { status ->
                    FilterChip(
                        selected = filter.status == status,
                        onClick = { onUpdate { it.copy(status = if (it.status == status) null else status) } },
                        label = { Text(status.label) }
                    )
                }
            }

            Text("Priority", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filter.priority == null,
                    onClick = { onUpdate { it.copy(priority = null) } },
                    label = { Text("All") }
                )
                TaskPriority.entries.forEach { p ->
                    FilterChip(
                        selected = filter.priority == p,
                        onClick = { onUpdate { it.copy(priority = if (it.priority == p) null else p) } },
                        label = { Text(p.label) }
                    )
                }
            }

            if (userSubjects.isNotEmpty()) {
                Text("Subject", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = filter.subject == null,
                        onClick = { onUpdate { it.copy(subject = null) } },
                        label = { Text("All") }
                    )
                    userSubjects.forEach { subj ->
                        FilterChip(
                            selected = filter.subject == subj,
                            onClick = { onUpdate { it.copy(subject = if (it.subject == subj) null else subj) } },
                            label = { Text(subj) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("Apply")
            }
        }
    }
}
