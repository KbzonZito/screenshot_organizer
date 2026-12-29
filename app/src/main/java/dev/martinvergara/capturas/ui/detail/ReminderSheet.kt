package dev.martinvergara.capturas.ui.detail

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.analysis.FoundType
import dev.martinvergara.capturas.index.Found
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.ui.components.LineButton
import dev.martinvergara.capturas.ui.components.formatDate
import dev.martinvergara.capturas.work.Reminders
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/** "Remind me of this": the usual moments, the date read in the screenshot, or any other. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderSheet(shot: Screenshot, found: List<Found>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = ZoneId.systemDefault()
    val now = remember { LocalDateTime.now() }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    var pickingDay by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(!Reminders.canNotify(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { denied = !it }

    fun set(at: LocalDateTime) {
        scope.launch {
            Reminders.set(context, shot.id, at.atZone(zone).toInstant().toEpochMilli())
            // Asked for when it is first needed; the reminder is set either way
            if (denied && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else onDismiss()
        }
    }
    val dated = remember(found) {
        found.filter { it.type == FoundType.Date.name }.firstNotNullOfOrNull { f ->
            f.at?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime() }?.let { Reminders.before(it, it.toLocalTime() == LocalTime.MIDNIGHT, now) }
        }
    }
    val moment = remember { DateTimeFormatter.ofPattern("EEE d MMM, HH:mm") }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.remind_me), style = MaterialTheme.typography.titleLarge)
            if (denied) Text(stringResource(R.string.reminder_denied), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            shot.remindAt?.let { at ->
                Text(stringResource(R.string.reminder_set, formatDate(at)), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { scope.launch { Reminders.cancel(context, shot.id); onDismiss() } }) { Text(stringResource(R.string.reminder_cancel)) }
            }
            LineButton(stringResource(R.string.remind_other), { pickingDay = true }, Modifier.fillMaxWidth())
            dated?.let { LineButton(stringResource(R.string.remind_dated, it.format(moment)), { set(it) }, Modifier.fillMaxWidth()) }
            Reminders.presets(now).entries.reversed().forEach { (preset, at) ->
                val name = when (preset) {
                    Reminders.Preset.Tonight -> R.string.remind_tonight
                    Reminders.Preset.Tomorrow -> R.string.remind_tomorrow
                    Reminders.Preset.Saturday -> R.string.remind_saturday
                }
                LineButton(stringResource(name) + " · " + at.format(DateTimeFormatter.ofPattern("HH:mm")), { set(at) }, Modifier.fillMaxWidth())
            }
        }
    }
    if (pickingDay) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { pickingDay = false },
            confirmButton = {
                TextButton(enabled = state.selectedDateMillis != null, onClick = {
                    pickingDay = false
                    day = Instant.ofEpochMilli(state.selectedDateMillis!!).atZone(ZoneOffset.UTC).toLocalDate()
                }) { Text(stringResource(R.string.next)) }
            },
            dismissButton = { TextButton(onClick = { pickingDay = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state) }
    }
    day?.let { picked ->
        val state = rememberTimePickerState(9, 0)
        val at = picked.atTime(state.hour, state.minute)
        AlertDialog(
            onDismissRequest = { day = null },
            text = { TimePicker(state) },
            confirmButton = { TextButton(enabled = at.isAfter(LocalDateTime.now()), onClick = { day = null; set(at) }) { Text(stringResource(R.string.save)) } },
            dismissButton = { TextButton(onClick = { day = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
