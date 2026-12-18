package com.mkoussa.mkprod.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mkoussa.mkprod.data.Cloud
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

/** A pull-to-refresh list, centered and width-limited on tablets. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefreshList(cloud: Cloud, content: LazyListScope.() -> Unit) {
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    PullToRefreshBox(isRefreshing = refreshing, onRefresh = { refreshing = true; scope.launch { cloud.sync(); refreshing = false } }, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = 840.dp).fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    }
}

fun LazyListScope.header(text: String) = item(key = "h-$text") {
    Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
}

fun LazyListScope.empty(text: String) = item(key = "empty-$text") {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp).fillMaxWidth())
}

@Composable
fun TextPrompt(title: String, label: String, initial: String = "", confirm: String = "Save", required: Boolean = true, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, label = { Text(label) }, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { Button({ onConfirm(text.trim()); onDismiss() }, enabled = !required || text.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun Confirm(title: String, message: String, ok: String, onDismiss: () -> Unit, onOk: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { Button({ onOk(); onDismiss() }) { Text(ok) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** Picks a calendar day; returns noon local time, which keeps the same day in every time zone the team is in. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPicker(initial: Date?, onDismiss: () -> Unit, onPick: (Date?) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial?.let { utcMidnight(it) })
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton({ onPick(state.selectedDateMillis?.let(::localNoon)); onDismiss() }) { Text("Set") } },
        dismissButton = { Column { TextButton({ onPick(null); onDismiss() }) { Text("Clear") } } },
    ) { DatePicker(state) }
}

private fun utcMidnight(d: Date): Long {
    val local = Calendar.getInstance().apply { time = d }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear(); set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

private fun localNoon(utcMillis: Long): Date {
    val u = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
    return Calendar.getInstance().apply {
        clear(); set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH), 12, 0)
    }.time
}
