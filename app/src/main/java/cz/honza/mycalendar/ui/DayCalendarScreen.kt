package cz.honza.mycalendar.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cz.honza.mycalendar.R
import cz.honza.mycalendar.data.CalendarData
import cz.honza.mycalendar.data.CalendarEvent
import cz.honza.mycalendar.data.CalendarRepository
import cz.honza.mycalendar.data.weekStart
import cz.honza.mycalendar.reminders.EventReminders
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.UUID

internal enum class CalendarView(val label: Int) {
    DAY(R.string.view_day), WEEK(R.string.view_week), MONTH(R.string.view_month)
}

internal data class CalendarDestination(val day: LocalDate, val view: CalendarView = CalendarView.DAY)

@Composable
internal fun CalendarScreen(
    data: CalendarData, repository: CalendarRepository, destination: CalendarDestination?, onOpened: () -> Unit
) {
    var selectedDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var view by rememberSaveable { mutableStateOf(CalendarView.DAY) }
    var editingCycle by rememberSaveable { mutableStateOf(false) }
    val cycle by repository.cycle.collectAsState()
    var editingEventId by rememberSaveable { mutableStateOf<String?>(null) }
    var newEventDate by rememberSaveable { mutableLongStateOf(selectedDay) }
    var newEventStart by rememberSaveable { mutableIntStateOf(9 * 60) }
    var settingsPage by rememberSaveable { mutableStateOf("") }
    val date = LocalDate.ofEpochDay(selectedDay)
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    val screenState = rememberSaveableStateHolder()
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        EventReminders.refresh(context)
    }

    fun selectDate(day: LocalDate) {
        focus.clearFocus()
        selectedDay = day.toEpochDay()
    }

    fun addEvent(day: LocalDate, minute: Int) {
        newEventDate = day.toEpochDay()
        newEventStart = minute
        editingEventId = UUID.randomUUID().toString()
    }

    LaunchedEffect(destination) {
        if (destination != null) {
            view = destination.view
            editingEventId = null
            editingCycle = false
            settingsPage = ""
            selectDate(destination.day)
            onOpened()
        }
    }

    if (settingsPage.isNotEmpty()) {
        val back: () -> Unit = { settingsPage = if (settingsPage == "settings") "" else "settings" }
        BackHandler(onBack = back)
        when (settingsPage) {
            "settings" -> CalendarSettings(
                repository, data.groups,
                onDismiss = back,
                onEditGroup = { settingsPage = "group/${it.orEmpty()}" },
                onSync = { settingsPage = "sync" }
            )
            "sync" -> SyncSettings(repository, back)
            else -> {
                val groupId = settingsPage.substringAfter('/').ifEmpty { null }
                val group = data.groups.firstOrNull { it.id == groupId }
                GroupEditor(
                    group,
                    onDismiss = back,
                    onSave = { repository.saveGroup(it); back() },
                    onDelete = { repository.deleteGroup(it); back() }
                )
            }
        }
        return
    }

    screenState.SaveableStateProvider("calendar") {
        Scaffold(containerColor = MaterialTheme.colorScheme.surface) { insets ->
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).imePadding(),
                contentAlignment = Alignment.TopCenter
            ) {
                val wide = maxWidth >= 680.dp
                val short = maxHeight < 400.dp || (view == CalendarView.DAY && !wide && maxHeight < 510.dp)
                val pageScroll = rememberScrollState()
                val timelineScroll = rememberScrollState()
                val noteScroll = rememberScrollState()
                val pageModifier = if (short) Modifier.verticalScroll(pageScroll) else Modifier
                val monthModifier = if (short) Modifier else Modifier.verticalScroll(timelineScroll)
                val horizontalPadding = if (wide) 24.dp else 12.dp

                Column(
                    modifier = Modifier.widthIn(max = 1360.dp).fillMaxWidth().then(pageModifier)
                        .padding(horizontal = horizontalPadding).padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CalendarControls(
                        view,
                        onModeChange = { focus.clearFocus(); view = it },
                        onAdd = { addEvent(date, 9 * 60) },
                        onSettings = { settingsPage = "settings" }
                    )
                    CalendarHeader(date, view, wide, ::selectDate)

                    val body = if (short) Modifier else Modifier.weight(1f)
                    val showDay: (LocalDate) -> Unit = { day ->
                        selectDate(day)
                        view = CalendarView.DAY
                    }
                    val editEvent: (CalendarEvent) -> Unit = { event ->
                        newEventDate = event.date.toEpochDay()
                        newEventStart = event.start
                        editingEventId = event.id
                    }
                    val saveNote: (String) -> Unit = { repository.saveNote(date, it) }

                    val cycleStatus = cycle.statusOn(date)
                    val showCycle = { focus.clearFocus(); editingCycle = true }
                    if (view == CalendarView.MONTH) {
                        MonthCalendar(date, data, cycle, wide, showDay, body.then(monthModifier).padding(bottom = 16.dp))
                    } else if (view == CalendarView.WEEK) {
                        val dates = List(7) { date.weekStart().plusDays(it.toLong()) }
                        HourlySchedule(dates, date, data, cycle, ::addEvent, showDay, editEvent,
                            modifier = body.padding(bottom = 16.dp), scrollWithin = !short)
                    } else if (wide) {
                        Row(body.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            HourlySchedule(
                                listOf(date), date, data, cycle, ::addEvent, showDay, editEvent,
                                Modifier.weight(1.65f).padding(bottom = 16.dp), scrollWithin = !short
                            )
                            val scroll = if (short) Modifier else Modifier.verticalScroll(noteScroll)
                            Column(Modifier.weight(1f).then(scroll).padding(bottom = 16.dp)) {
                                DayCycleControl(cycleStatus, showCycle)
                                DayNote(date, data.notes[date].orEmpty(), saveNote, 5)
                            }
                        }
                    } else {
                        Column(
                            modifier = body.fillMaxWidth().padding(bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DayCycleControl(cycleStatus, showCycle)
                            DayNote(date, data.notes[date].orEmpty(), saveNote, 2, maxLines = 3)
                            HourlySchedule(listOf(date), date, data, cycle, ::addEvent, showDay, editEvent,
                                if (short) Modifier else Modifier.weight(1f), scrollWithin = !short)
                        }
                    }
                }
            }
        }
    }

    if (editingCycle) {
        CycleEditor(date in cycle.starts, date in cycle.ends, onDismiss = { editingCycle = false },
            onSave = { start, end ->
                repository.setCycleMarkers(date, start, end)
                editingCycle = false
            })
    }

    editingEventId?.let { id ->
        key(id) {
            EventEditor(
                id, data.events.firstOrNull { it.id == id },
                LocalDate.ofEpochDay(newEventDate), newEventStart, data.groups,
                onDismiss = { editingEventId = null },
                onSave = { event ->
                    repository.saveEvent(event)
                    editingEventId = null
                    if (event.reminders.isNotEmpty() && Build.VERSION.SDK_INT >= 33 &&
                        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onDelete = { repository.deleteEvent(id); editingEventId = null }
            )
        }
    }

}

@Composable
private fun CalendarControls(
    view: CalendarView,
    onModeChange: (CalendarView) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        SingleChoiceSegmentedButtonRow {
            CalendarView.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = view == mode, onClick = { onModeChange(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, CalendarView.entries.size)
                ) { Text(stringResource(mode.label)) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onAdd) { Text(stringResource(R.string.add_event)) }
            IconButton(onClick = onSettings) {
                Icon(painterResource(R.drawable.ic_calendar_settings), stringResource(R.string.settings))
            }
        }
    }
}

@Composable
private fun CalendarHeader(date: LocalDate, view: CalendarView, wide: Boolean, onDateChange: (LocalDate) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        val padding = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        if (wide) {
            Row(
                modifier = padding,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DateHeading(date, view, Modifier.weight(1f))
                CalendarNavigation(date, view, onDateChange)
            }
        } else {
            Column(modifier = padding, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DateHeading(date, view)
                CalendarNavigation(date, view, onDateChange)
            }
        }
    }
}

@Composable
private fun DateHeading(date: LocalDate, view: CalendarView, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val longDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)
    val shortDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale)
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.FULL, locale).replaceFirstChar { it.titlecase(locale) }
    val title = when (view) {
        CalendarView.DAY -> weekday
        CalendarView.WEEK -> stringResource(R.string.week_heading)
        CalendarView.MONTH -> date.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))
            .replaceFirstChar { it.titlecase(locale) }
    }
    val dateText = when (view) {
        CalendarView.DAY -> date.format(longDate)
        CalendarView.WEEK -> {
            val monday = date.weekStart()
            stringResource(R.string.date_range, monday.format(shortDate), monday.plusDays(6).format(shortDate))
        }
        CalendarView.MONTH -> null
    }

    Column(modifier.semantics(mergeDescendants = true) {
        heading()
        liveRegion = LiveRegionMode.Polite
    }) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        if (dateText != null) Text(dateText, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun CalendarNavigation(date: LocalDate, view: CalendarView, onDateChange: (LocalDate) -> Unit) {
    val arrow = painterResource(R.drawable.ic_day_arrow)
    val (previousLabel, nextLabel) = when (view) {
        CalendarView.DAY -> R.string.previous_day to R.string.next_day
        CalendarView.WEEK -> R.string.previous_week to R.string.next_week
        CalendarView.MONTH -> R.string.previous_month to R.string.next_month
    }
    fun shift(amount: Long) = when (view) {
        CalendarView.DAY -> date.plusDays(amount)
        CalendarView.WEEK -> date.plusWeeks(amount)
        CalendarView.MONTH -> date.plusMonths(amount)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedIconButton(onClick = { onDateChange(shift(-1)) }) {
            Icon(
                arrow,
                stringResource(previousLabel),
                modifier = Modifier.rotate(180f)
            )
        }
        Button(onClick = { onDateChange(LocalDate.now()) }) { Text(stringResource(R.string.today)) }
        OutlinedIconButton(onClick = { onDateChange(shift(1)) }) {
            Icon(arrow, stringResource(nextLabel))
        }
    }
}

@Composable
private fun DayNote(
    date: LocalDate, note: String, save: (String) -> Unit, minLines: Int, maxLines: Int = 8
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        key(date) {
            OutlinedTextField(
                value = note, onValueChange = save, modifier = Modifier.fillMaxWidth().padding(12.dp),
                label = { Text(stringResource(R.string.day_note)) },
                supportingText = { Text(stringResource(R.string.day_note_autosave)) },
                textStyle = MaterialTheme.typography.bodyLarge,
                shape = MaterialTheme.shapes.medium,
                minLines = minLines, maxLines = maxLines
            )
        }
    }
}
