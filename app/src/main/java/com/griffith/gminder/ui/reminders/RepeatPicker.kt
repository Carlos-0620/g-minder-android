package com.griffith.gminder.ui.reminders

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.griffith.gminder.reminders.WeeklySchedule

@Composable
fun RepeatPicker(days: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Repeat weekly", modifier = Modifier.weight(1f))
        Switch(checked = days != 0, onCheckedChange = { onChange(if (it) WeeklySchedule.maskOf(1) else 0) },
            modifier = Modifier.semantics { contentDescription = "Repeat weekly" })
    }
    if (days != 0) {
        (1..7).toList().chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { day ->
                    val bit = WeeklySchedule.maskOf(day)
                    FilterChip(selected = days and bit != 0, onClick = {
                        val updated = days xor bit
                        if (updated != 0) onChange(updated)
                    }, label = { Text(WeeklySchedule.dayName(day).take(3)) },
                        modifier = Modifier.semantics { contentDescription = WeeklySchedule.dayName(day) })
                }
            }
        }
        Text("After completion, this reminder becomes active again on the next selected day.", style = MaterialTheme.typography.bodySmall)
    }
}
