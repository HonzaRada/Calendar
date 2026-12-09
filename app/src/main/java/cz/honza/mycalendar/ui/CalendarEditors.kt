package cz.honza.mycalendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cz.honza.mycalendar.R
import cz.honza.mycalendar.data.CalendarColor
import cz.honza.mycalendar.data.CalendarEvent
import cz.honza.mycalendar.data.CalendarGroup
import cz.honza.mycalendar.data.RepeatRule
import cz.honza.mycalendar.data.clockText
import cz.honza.mycalendar.data.eventStickers
import cz.honza.mycalendar.data.reminderOffsets
import cz.honza.mycalendar.ui.theme.forCalendar
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.UUID
import kotlin.math.roundToInt

private enum class EventTimeField(val label: Int, val lastHour: Int) {
    START(R.string.event_start, 23),
    END(R.string.event_end, 24)
}

private const val MINUTE_INTERVAL = 5
private const val LAST_MINUTE_TICK = 11

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EventEditor(
    id: String,
    event: CalendarEvent?,
    defaultDate: LocalDate,
    defaultStart: Int,
    groups: List<CalendarGroup>,
    onDismiss: () -> Unit,
    onSave: (CalendarEvent) -> Unit,
    onDelete: () -> Unit
) {
    var title by rememberSaveable { mutableStateOf(event?.title.orEmpty()) }
    var day by rememberSaveable { mutableLongStateOf((event?.date ?: defaultDate).toEpochDay()) }
    var start by rememberSaveable { mutableIntStateOf(event?.start ?: defaultStart) }
    var end by rememberSaveable { mutableIntStateOf(event?.end ?: (defaultStart + 60).coerceAtMost(1440)) }
    var allDay by rememberSaveable { mutableStateOf(event?.allDay == true) }
    var groupId by rememberSaveable { mutableStateOf(event?.groupId ?: "other") }
    var sticker by rememberSaveable { mutableStateOf(event?.sticker.orEmpty()) }
    var repeat by rememberSaveable { mutableStateOf(event?.repeat ?: RepeatRule.NONE) }
    var reminders by rememberSaveable { mutableStateOf(event?.reminders.orEmpty().toIntArray()) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    var timeField by rememberSaveable { mutableStateOf<EventTimeField?>(null) }
    val scrollState = rememberScrollState()
    val group = groups.firstOrNull { it.id == groupId } ?: groups.first { it.id == "other" }
    val date = LocalDate.ofEpochDay(day)
    val locale = LocalConfiguration.current.locales[0]
    val formattedDate = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
    val validTimes = end > start

    timeField?.let { field ->
        EventTimeDialog(
            field = field,
            time = if (field == EventTimeField.START) start else end,
            onDismiss = { timeField = null },
            onConfirm = {
                when (field) {
                    EventTimeField.START -> start = it
                    EventTimeField.END -> end = it
                }
                timeField = null
            }
        )
        return
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = day * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { day = Math.floorDiv(it, 86_400_000L) }
                    showDatePicker = false
                }) { Text(stringResource(R.string.select_date)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.cancel)) }
            }
        ) { DatePicker(pickerState) }
        return
    }

    if (showDelete) {
        val message = if (event?.repeat == null || event.repeat == RepeatRule.NONE) R.string.delete_event_message
            else R.string.delete_series_message
        ConfirmDelete(R.string.delete_event, message, { showDelete = false }, onDelete)
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (event == null) R.string.new_event else R.string.edit_event)) },
        text = {
            Column(Modifier.verticalScroll(scrollState), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    title, { title = it }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.event_name)) },
                    singleLine = true, isError = submitted && title.isBlank()
                )
                OutlinedButton(onClick = { showDatePicker = true }) {
                    Text(stringResource(R.string.event_date, formattedDate))
                }
                Row(
                    Modifier.fillMaxWidth().toggleable(allDay, role = Role.Switch) { allDay = it },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.event_all_day))
                    Switch(checked = allDay, onCheckedChange = null)
                }
                if (!allDay) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EventTimeButton(EventTimeField.START, start, Modifier.weight(1f)) {
                            timeField = EventTimeField.START
                        }
                        EventTimeButton(EventTimeField.END, end, Modifier.weight(1f)) {
                            timeField = EventTimeField.END
                        }
                    }
                    if (submitted && !validTimes) {
                        Text(stringResource(R.string.invalid_times), color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text(stringResource(R.string.repeat_title), style = MaterialTheme.typography.labelLarge)
                RepeatSelector(repeat) { repeat = it }
                if (event != null && event.repeat != RepeatRule.NONE) {
                    Text(stringResource(R.string.edit_series_hint), style = MaterialTheme.typography.bodySmall)
                }
                Text(stringResource(R.string.event_reminders), style = MaterialTheme.typography.labelLarge)
                if (allDay) {
                    Text(stringResource(R.string.all_day_reminder_time), style = MaterialTheme.typography.bodySmall)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (lead in reminderOffsets) {
                        val label = when (lead) {
                            0 -> stringResource(R.string.reminder_at_start)
                            1440 -> stringResource(R.string.reminder_day_before)
                            else -> stringResource(R.string.reminder_minutes_before, lead)
                        }
                        FilterChip(selected = lead in reminders, onClick = {
                            reminders = if (lead in reminders) reminders.filter { it != lead }.toIntArray()
                                else reminders + lead
                        }, label = { Text(label) })
                    }
                }
                Text(stringResource(R.string.event_calendar), style = MaterialTheme.typography.labelLarge)
                GroupSelector(groups, group) { groupId = it.id }

                Text(stringResource(R.string.event_sticker), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = sticker.isEmpty(), onClick = { sticker = "" },
                        label = { Text(stringResource(R.string.no_sticker)) }
                    )
                    for (emoji in eventStickers) {
                        FilterChip(
                            selected = sticker == emoji,
                            onClick = { sticker = emoji },
                            label = { Text(emoji) }
                        )
                    }
                }
                OutlinedTextField(
                    sticker, { sticker = it }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.custom_emoji)) },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                submitted = true
                if (title.isNotBlank() && (allDay || validTimes)) {
                    val savedStart = if (validTimes) start else defaultStart
                    val savedEnd = if (validTimes) end else (defaultStart + 60).coerceAtMost(1440)
                    onSave(CalendarEvent(id, date, savedStart, savedEnd, title.trim(), group.id, sticker.trim(),
                        repeat, reminders.sorted(), event?.zone ?: ZoneId.systemDefault().id, allDay))
                }
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            Row {
                if (event != null) {
                    TextButton(onClick = { showDelete = true }) { Text(stringResource(R.string.delete)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        }
    )
}

@Composable
private fun RepeatSelector(repeat: RepeatRule, onChange: (RepeatRule) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text(stringResource(repeat.label)) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (rule in RepeatRule.entries) {
                DropdownMenuItem(text = { Text(stringResource(rule.label)) }, onClick = {
                    onChange(rule)
                    expanded = false
                })
            }
        }
    }
}

@Composable
private fun EventTimeButton(field: EventTimeField, time: Int, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(field.label), style = MaterialTheme.typography.labelMedium)
            Text(clockText(time), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun EventTimeDialog(field: EventTimeField, time: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var draft by rememberSaveable { mutableIntStateOf(time) }
    val hour = draft / 60
    val minuteTick = ((draft % 60) / MINUTE_INTERVAL.toFloat()).roundToInt().coerceAtMost(LAST_MINUTE_TICK)
    val hoursLabel = stringResource(R.string.event_time_hours)
    val minutesLabel = stringResource(R.string.event_time_minutes)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(field.label)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    clockText(draft),
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(hoursLabel, style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = hour.toFloat(),
                    onValueChange = { value ->
                        val selectedHour = value.roundToInt()
                        val minute = if (selectedHour == 24) 0 else minuteTick * MINUTE_INTERVAL
                        draft = selectedHour * 60 + minute
                    },
                    valueRange = 0f..field.lastHour.toFloat(),
                    steps = field.lastHour - 1,
                    modifier = Modifier.semantics { contentDescription = hoursLabel }
                )
                Text(minutesLabel, style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = (minuteTick * MINUTE_INTERVAL).toFloat(),
                    onValueChange = { draft = hour * 60 + it.roundToInt() },
                    valueRange = 0f..(LAST_MINUTE_TICK * MINUTE_INTERVAL).toFloat(),
                    steps = LAST_MINUTE_TICK - 1,
                    enabled = hour < 24,
                    modifier = Modifier.semantics { contentDescription = minutesLabel }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(draft) }) { Text(stringResource(R.string.event_time_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun GroupSelector(groups: List<CalendarGroup>, selected: CalendarGroup, onSelected: (CalendarGroup) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { GroupLabel(selected) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (group in groups) {
                DropdownMenuItem(
                    text = { GroupLabel(group) },
                    onClick = { onSelected(group); expanded = false }
                )
            }
        }
    }
}

@Composable
internal fun GroupEditor(
    group: CalendarGroup?,
    onDismiss: () -> Unit,
    onSave: (CalendarGroup) -> Unit,
    onDelete: (String) -> Unit
) {
    val originalName = group?.let { groupName(it) }.orEmpty()
    var name by rememberSaveable { mutableStateOf(originalName) }
    var customColor by rememberSaveable { mutableStateOf(group?.customColor) }
    var validColor by rememberSaveable { mutableStateOf(true) }
    var delete by rememberSaveable { mutableStateOf(false) }
    val draft = group ?: CalendarGroup("", null, CalendarColor.PRIMARY)
    val defaultColor = MaterialTheme.colorScheme.forCalendar(draft.copy(customColor = null)).accent.toArgb() and 0xFFFFFF

    SettingsPage(
        stringResource(if (group == null) R.string.new_calendar else R.string.edit_calendar),
        onDismiss,
        actions = {
            TextButton(enabled = name.isNotBlank() && validColor, onClick = {
                val savedName = if (group?.name == null && group?.defaultName != null && name.trim() == originalName) null else name.trim()
                onSave(draft.copy(id = group?.id ?: UUID.randomUUID().toString(), name = savedName, customColor = customColor))
            }) { Text(stringResource(R.string.save)) }
        }
    ) {
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.calendar_name)) }, singleLine = true)
        Text(stringResource(R.string.calendar_color), style = MaterialTheme.typography.labelLarge)
        CalendarColorWheel(customColor, defaultColor, { validColor = it }) { customColor = it }
        if (group != null && group.defaultName == null) {
            TextButton(onClick = { delete = true }) { Text(stringResource(R.string.delete_calendar)) }
        }
    }
    if (delete && group != null) {
        ConfirmDelete(R.string.delete_calendar, R.string.delete_calendar_message, { delete = false }) { onDelete(group.id) }
    }
}

@Composable
private fun ConfirmDelete(title: Int, message: Int, onCancel: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(message)) },
        confirmButton = { TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
internal fun groupName(group: CalendarGroup): String =
    group.name ?: stringResource(group.defaultName ?: R.string.calendar_other)

@Composable
internal fun GroupLabel(group: CalendarGroup) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val colors = MaterialTheme.colorScheme
        val shape = MaterialTheme.shapes.small
        Box(Modifier.size(14.dp).background(colors.forCalendar(group).accent, shape).border(1.dp, colors.outline, shape))
        Text(groupName(group))
    }
}
