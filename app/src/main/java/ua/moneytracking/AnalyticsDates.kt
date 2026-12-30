package ua.moneytracking

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal val analyticsDateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy", uk)

@Composable
internal fun AnalyticsDateBar(
    period: AnalyticsPeriod,
    canStep: Boolean,
    onStep: (Long) -> Unit,
    onChooseDates: () -> Unit
) {
    Surface(color = Panel, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (canStep) IconButton(onClick = { onStep(-1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Попередній період")
            }
            TextButton(onClick = onChooseDates, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.CalendarMonth, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                val from = period.from.format(analyticsDateFormat)
                val through = period.through.format(analyticsDateFormat)
                Text(if (from == through) from else "$from – $through")
            }
            if (canStep) IconButton(onClick = { onStep(1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Наступний період")
            }
        }
    }
}

@Composable
internal fun AnalyticsDateDialog(period: AnalyticsPeriod, dismiss: () -> Unit, apply: (AnalyticsPeriod) -> Unit) {
    var fromDay by rememberSaveable { mutableLongStateOf(period.from.toEpochDay()) }
    var throughDay by rememberSaveable { mutableLongStateOf(period.through.toEpochDay()) }
    val from = LocalDate.ofEpochDay(fromDay)
    val through = LocalDate.ofEpochDay(throughDay)
    val valid = from <= through
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Власний період") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AnalyticsDateButton("Від", from) { fromDay = it.toEpochDay() }
                AnalyticsDateButton("До включно", through) { throughDay = it.toEpochDay() }
                if (!valid) Text("Кінцева дата має бути не раніше початкової.", color = Red)
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { apply(AnalyticsPeriod(from, through)) }) { Text("Застосувати") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Скасувати") } }
    )
}

@Composable
private fun AnalyticsDateButton(label: String, date: LocalDate, change: (LocalDate) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
        DatePickerDialog(context, { _, year, month, day ->
            change(LocalDate.of(year, month + 1, day))
        }, date.year, date.monthValue - 1, date.dayOfMonth).show()
    }) {
        Text("$label · ${date.format(analyticsDateFormat)}")
    }
}
