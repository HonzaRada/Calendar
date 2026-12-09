package cz.honza.mycalendar

import android.app.ActivityManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import cz.honza.mycalendar.data.AppThemeMode
import cz.honza.mycalendar.data.CalendarRepository
import cz.honza.mycalendar.reminders.EventReminders
import cz.honza.mycalendar.ui.CalendarDestination
import cz.honza.mycalendar.ui.CalendarScreen
import cz.honza.mycalendar.ui.CalendarView
import cz.honza.mycalendar.ui.theme.MyCalendarTheme
import cz.honza.mycalendar.widget.CalendarWidget
import cz.honza.mycalendar.widget.MonthWidget
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var destination by mutableStateOf<CalendarDestination?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureTaskIcon()
        enableEdgeToEdge()
        val repository = CalendarRepository.get(this)
        if (savedInstanceState == null) receiveCalendarDestination(intent)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                CalendarWidget.refresh(this@MainActivity, repository.data.value)
                EventReminders.refresh(this@MainActivity)
                while (true) {
                    repository.sync()
                    delay(12_000)
                }
            }
        }

        setContent {
            val theme by repository.themeMode.collectAsState()
            val dark = when (theme) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT, AppThemeMode.PINK_CLOUD -> false
                AppThemeMode.DARK, AppThemeMode.PINK_STORM -> true
            }
            MyCalendarTheme(themeMode = theme, darkTheme = dark) {
                val surface = MaterialTheme.colorScheme.surface.toArgb()
                LaunchedEffect(dark, surface) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                        navigationBarStyle = SystemBarStyle.auto(surface, surface) { dark }
                    )
                }
                val data by repository.data.collectAsState()
                CalendarScreen(data, repository, destination, onOpened = { destination = null })
            }
        }
    }

    @Suppress("DEPRECATION") // The resource-based constructor is used only on API 28–32.
    private fun configureTaskIcon() {
        val label = getString(R.string.app_name)
        val icon = R.mipmap.ic_launcher
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> setTaskDescription(
                ActivityManager.TaskDescription.Builder().setLabel(label).setIcon(icon).build()
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> setTaskDescription(
                ActivityManager.TaskDescription(label, icon)
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receiveCalendarDestination(intent)
    }

    private fun receiveCalendarDestination(intent: Intent) {
        fun date(extra: String) = runCatching {
            LocalDate.ofEpochDay(intent.getLongExtra(extra, Long.MIN_VALUE))
        }.getOrNull()?.takeIf { it.year in 1..9999 }

        destination = when (intent.action) {
            CalendarWidget.OPEN_TODAY -> CalendarDestination(LocalDate.now())
            MonthWidget.OPEN_MONTH -> date(MonthWidget.EXTRA_DAY)?.let { CalendarDestination(it, CalendarView.MONTH) }
            MonthWidget.OPEN_DAY -> date(MonthWidget.EXTRA_DAY)?.let { CalendarDestination(it) }
            EventReminders.OPEN_REMINDER -> date(EventReminders.EXTRA_DATE)?.let { CalendarDestination(it) }
            else -> null
        }
    }
}
