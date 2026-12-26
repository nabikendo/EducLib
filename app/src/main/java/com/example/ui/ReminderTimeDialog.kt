package com.example.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTonalElevationEnabled
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** O relógio do Material 3 para escolher a hora do resumo diário; o teclado troca o relógio pelos números. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderTimeDialog(minuteOfDay: Int, onDismiss: () -> Unit, onChoose: (Int) -> Unit) {
    val time = rememberTimePickerState(initialHour = minuteOfDay / 60, initialMinute = minuteOfDay % 60, is24Hour = true)
    var typing by rememberSaveable { mutableStateOf(false) }
    val mode = if (typing) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker
    // sem a tinta de elevação, que só este diálogo aplica: o fundo fica igual ao dos outros
    CompositionLocalProvider(LocalTonalElevationEnabled provides false) {
        TimePickerDialog(
            onDismissRequest = onDismiss,
            title = { Text("Horário do lembrete", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 20.dp)) },
            confirmButton = { TextButton(onClick = { onChoose(time.hour * 60 + time.minute) }) { Text("OK") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
            modeToggleButton = { TimePickerDialogDefaults.DisplayModeToggle(onDisplayModeChange = { typing = !typing }, displayMode = mode) }
        ) {
            if (typing) TimeInput(state = time) else TimePicker(state = time)
        }
    }
}
