package com.example.a2

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.example.a2.data.DeveloperSettingsRepository
import com.example.a2.link.DesktopLinkHost
import com.example.a2.link.DesktopLinkService
import com.example.a2.ui.AppRoot
import com.example.a2.ui.theme.A2Theme
import com.example.a2.ui.theme.StarfieldBackground
import com.example.a2.voice.isAskMimiLaunch

class MainActivity : ComponentActivity() {
    // An incrementing counter rather than a plain boolean: AppRoot/CalendarScreen key a
    // LaunchedEffect off this value to open the Log Habit panel, and a key needs to actually
    // *change* to re-fire — a boolean re-set to the same `true` (e.g. tapping "+" twice in a row
    // without the app ever leaving Calendar) wouldn't trigger a second LaunchedEffect run.
    private var openLogHabitSignal by mutableIntStateOf(0)

    // The same idea for "talk to Mimi": raised each time the app is opened from the Ask Mimi icon (or its shortcut), which opens the Ask Mimi page already listening.
    private var askMimiSignal by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        // Keep Desktop link available to the desktop app, unless the user switched it off.
        DesktopLinkService.startIfEnabled(this)
        setContent {
            A2Theme {
                // Black, with the slow starry snow drawn on it ONCE here, behind everything: the pages' own backgrounds are transparent
                // (see the theme's `background`), so the stars show through wherever a page has no card or text. The stars ALWAYS drift
                // (2026-11-27): until then they stood still while Android's battery saver was on (and it is on, all the time, on this phone),
                // which looked like they were broken. Nothing here asks the system whether it is saving power or has animations off.
                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                    StarfieldBackground(animate = true)
                    Surface(modifier = Modifier.fillMaxSize(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) {
                        val permissionLauncher = rememberLauncherForActivityResult(
                            ActivityResultContracts.RequestPermission(),
                        ) { }

                        LaunchedEffect(Unit) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }

                        AppRoot(openLogHabitSignal = openLogHabitSignal, askMimiSignal = askMimiSignal)
                    }
                }
            }
        }
    }

    // While Mimi is on the screen the PC can always reach it — whatever page is open and whether or not the always-on switch is on — and is told the phone is
    // here, so the PC picks up the phone's data the moment it is opened (2026-11-27). Nothing listens once the app is out of sight (unless the always-on
    // switch or the Wi-Fi check-in asks for it).
    override fun onStart() {
        super.onStart()
        DesktopLinkHost.acquire(this, DesktopLinkHost.APP_OWNER)
        DesktopLinkHost.announce(this)
    }

    override fun onStop() {
        DesktopLinkHost.release(DesktopLinkHost.APP_OWNER)
        super.onStop()
    }

    // Reference mode (called Developer Mode inside the code) lasts two hours; coming back to the app after a long time away finds it already off.
    override fun onResume() {
        super.onResume()
        DeveloperSettingsRepository.getInstance(this).expireIfDue()
    }

    // FLAG_ACTIVITY_SINGLE_TOP on the notification's PendingIntent routes a tap here instead of
    // creating a second instance, since this is the app's only Activity.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent != null && !intent.getBooleanExtra(EXTRA_ASK_MIMI_HANDLED, false) && isAskMimiLaunch(intent.action, intent.component?.className)) {
            // Marked as done at once, like the extra below, so recreating the activity from the same intent doesn't open the microphone again.
            intent.putExtra(EXTRA_ASK_MIMI_HANDLED, true)
            askMimiSignal++
        }
        if (intent?.getBooleanExtra(EXTRA_OPEN_LOG_HABIT, false) == true) {
            // Consumed immediately so a later recreation (e.g. a config change) doesn't re-open
            // the panel from a stale extra still sitting on the Activity's intent.
            intent.removeExtra(EXTRA_OPEN_LOG_HABIT)
            openLogHabitSignal++
        }
    }

    companion object {
        /** Set on the daily habit notification's "+" quick-add action — see
         * DailyHabitNotifier.quickAddAction. */
        const val EXTRA_OPEN_LOG_HABIT = "com.example.a2.EXTRA_OPEN_LOG_HABIT"

        /** Put on the intent once an Ask Mimi launch has been acted on. */
        private const val EXTRA_ASK_MIMI_HANDLED = "com.example.a2.EXTRA_ASK_MIMI_HANDLED"
    }
}
