package com.example.a2.reminder

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.a2.MainActivity
import com.example.a2.R
import com.example.a2.data.AppDatabase
import com.example.a2.data.CustomHabit
import com.example.a2.data.CustomHabitRepository

private const val NOTIFICATION_ID = 1_000_001

/** Only this many habits get their own quick-action button directly on the notification (in
 * [CustomHabit.sortOrder] order, matching every other habit list in the app) — the rest, plus any
 * one-off/custom pick, are reachable through the trailing "+" action instead. Android's own
 * notification chrome reliably renders about this many inline actions before truncating, and it
 * happens to match the reference example (🔥 📱 🍬 🍟 +) exactly. */
private const val MAX_DIRECT_HABIT_ACTIONS = 4

/**
 * Builds and posts the daily habit-logging notification — both the original "pick a habit for
 * today" prompt ([postDailyPrompt]) and, after a quick-log action fires, an updated confirmation
 * ([postConfirmation]). Both reuse the exact same [NOTIFICATION_ID] and the exact same set of
 * habit/"+" actions, so tapping one emoji doesn't make the notification disappear or duplicate —
 * the buttons stay live in case the user wants to correct or add another.
 *
 * Deliberately minimal content: no explanatory body text, just the habit emojis themselves (see
 * [emojiRow]) as both the compact preview text and the actual tappable actions — nothing is ever
 * recorded just because the notification appeared; only an explicit tap on an action does that.
 */
object DailyHabitNotifier {

    suspend fun postDailyPrompt(context: Context) {
        post(context, contentText = null)
    }

    suspend fun postConfirmation(context: Context, loggedHabit: CustomHabit, active: Boolean) {
        val verb = if (active) "logged" else "removed"
        post(context, contentText = "${loggedHabit.emoji} ${loggedHabit.name} $verb")
    }

    private suspend fun post(context: Context, contentText: String?) {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return

        val repo = CustomHabitRepository(AppDatabase.getInstance(context).customHabitDao())
        val habits = repo.allHabitsOnce()
        val directHabits = habits.take(MAX_DIRECT_HABIT_ACTIONS)

        val builder = NotificationCompat.Builder(context, NotificationHelper.DAILY_HABIT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Habits")
            .setContentText(contentText ?: emojiRow(directHabits))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setContentIntent(openAppPendingIntent(context))

        directHabits.forEach { habit -> builder.addAction(habitAction(context, habit)) }
        builder.addAction(quickAddAction(context))

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
        }
    }

    private fun emojiRow(habits: List<CustomHabit>): String = (habits.map { it.emoji } + "+").joinToString("   ")

    private fun habitAction(context: Context, habit: CustomHabit): NotificationCompat.Action {
        val intent = Intent(context, HabitQuickLogReceiver::class.java).apply {
            action = HabitQuickLogReceiver.ACTION_LOG_HABIT
            putExtra(HabitQuickLogReceiver.EXTRA_HABIT_ID, habit.id)
        }
        // Request code = habit id: without a distinct code per habit, PendingIntent.getBroadcast
        // would treat these as "the same" intent (Intent equality ignores extras) and collapse
        // them all onto one PendingIntent carrying whichever habit's extras were built last.
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            habit.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Action.Builder(
            IconCompat.createWithResource(context, R.drawable.ic_launcher_foreground),
            habit.emoji,
            pendingIntent,
        ).build()
    }

    /** Opens the app straight to the Log Habit panel for today, listing every habit (not just the
     * [MAX_DIRECT_HABIT_ACTIONS] shown directly) — see MainActivity/CalendarScreen's handling of
     * [MainActivity.EXTRA_OPEN_LOG_HABIT]. Unlike the emoji actions, this one does open the app:
     * picking from a longer list needs real UI, not a single button tap. */
    private fun quickAddAction(context: Context): NotificationCompat.Action {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_LOG_HABIT, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID + 1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Action.Builder(
            IconCompat.createWithResource(context, R.drawable.ic_launcher_foreground),
            "+",
            pendingIntent,
        ).build()
    }

    /** Tapping the notification body itself (not an action button) just opens the app plainly —
     * no deep link, matching ReminderWorker's content-tap behaviour. */
    private fun openAppPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
