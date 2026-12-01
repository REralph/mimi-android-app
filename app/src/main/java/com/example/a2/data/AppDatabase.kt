package com.example.a2.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.LocalDate

class Converters {
    @Suppress("DEPRECATION")
    @TypeConverter
    fun fromHabitDisplayType(value: HabitDisplayType): String = value.name

    @Suppress("DEPRECATION")
    @TypeConverter
    fun toHabitDisplayType(value: String): HabitDisplayType =
        runCatching { HabitDisplayType.valueOf(value) }.getOrDefault(HabitDisplayType.LAST_TIME)

    @TypeConverter
    fun fromHabitDisplayValues(values: Set<HabitDisplayValue>): String = values.joinToString(",") { it.name }

    @TypeConverter
    fun toHabitDisplayValues(value: String): Set<HabitDisplayValue> =
        value.split(",")
            .mapNotNull { entry -> runCatching { HabitDisplayValue.valueOf(entry.trim()) }.getOrNull() }
            .toSet()

    @TypeConverter
    fun fromGoalDurationsDays(values: List<Int>): String = values.joinToString(",")

    @TypeConverter
    fun toGoalDurationsDays(value: String): List<Int> =
        if (value.isBlank()) emptyList() else value.split(",").mapNotNull { it.trim().toIntOrNull() }

    @TypeConverter
    fun fromDayKind(value: DayKind): String = value.name

    @TypeConverter
    fun toDayKind(value: String): DayKind = runCatching { DayKind.valueOf(value) }.getOrDefault(DayKind.STRENGTH)

    @TypeConverter
    fun fromRepeatUnit(value: RepeatUnit): String = value.name

    @TypeConverter
    fun toRepeatUnit(value: String): RepeatUnit = runCatching { RepeatUnit.valueOf(value) }.getOrDefault(RepeatUnit.WEEKS)

    @TypeConverter
    fun fromDreamStatus(value: DreamStatus): String = value.name

    @TypeConverter
    fun toDreamStatus(value: String): DreamStatus = runCatching { DreamStatus.valueOf(value) }.getOrDefault(DreamStatus.SAVED)

    @TypeConverter
    fun fromGoalStartMode(value: GoalStartMode): String = value.name

    @TypeConverter
    fun toGoalStartMode(value: String): GoalStartMode = runCatching { GoalStartMode.valueOf(value) }.getOrDefault(GoalStartMode.LAST_RECORDED)
}

private val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `custom_habits` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`emoji` TEXT NOT NULL, " +
                "`name` TEXT NOT NULL, " +
                "`nickname` TEXT NOT NULL, " +
                "`colorArgb` INTEGER NOT NULL, " +
                "`showInInformation` INTEGER NOT NULL, " +
                "`sortOrder` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `custom_habit_logs` (" +
                "`dateEpochDay` INTEGER NOT NULL, " +
                "`habitId` INTEGER NOT NULL, " +
                "PRIMARY KEY(`dateEpochDay`, `habitId`), " +
                "FOREIGN KEY(`habitId`) REFERENCES `custom_habits`(`id`) ON DELETE CASCADE)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_custom_habit_logs_habitId` ON `custom_habit_logs` (`habitId`)",
        )
    }
}

/**
 * Retires the hardcoded Streak/Doomscrolling/Sweets/Junk habits: adds streak-config columns to
 * custom_habits, adds the custom_habit_checkins table, then migrates the four fixed habits and
 * every one of their historical habit_logs rows into custom_habits/custom_habit_logs (matched by
 * date), preserving their original emoji/colour and wiring Streak up as the streak habit that
 * Doomscrolling/Sweets/Junk each break. The original habit_logs table is left untouched (dormant) — nothing
 * drops it, so the source data survives even though the app no longer reads from it.
 */
private val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE custom_habits ADD COLUMN isStreakHabit INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE custom_habits ADD COLUMN breaksStreakOfHabitId INTEGER DEFAULT NULL")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `custom_habit_checkins` (" +
                "`dateEpochDay` INTEGER PRIMARY KEY NOT NULL)",
        )

        fun insertHabit(emoji: String, name: String, colorArgb: Int, isStreak: Boolean, breaksId: Long?): Long {
            db.execSQL(
                "INSERT INTO custom_habits " +
                    "(emoji, name, nickname, colorArgb, showInInformation, sortOrder, isStreakHabit, breaksStreakOfHabitId) " +
                    "VALUES (?, ?, ?, ?, 1, 0, ?, ?)",
                arrayOf<Any?>(emoji, name, name, colorArgb, if (isStreak) 1 else 0, breaksId),
            )
            db.query("SELECT last_insert_rowid()").use { cursor ->
                cursor.moveToFirst()
                return cursor.getLong(0)
            }
        }

        fun migrateLogs(oldHabitName: String, newHabitId: Long) {
            db.execSQL(
                "INSERT INTO custom_habit_logs (dateEpochDay, habitId) " +
                    "SELECT dateEpochDay, ? FROM habit_logs WHERE habit = ?",
                arrayOf<Any?>(newHabitId, oldHabitName),
            )
        }

        val streakId = insertHabit("🔥", "Streak", 0xFF81D4FA.toInt(), isStreak = true, breaksId = null)
        val doomscrollingId = insertHabit("📱", "Doomscrolling", 0xFFF44336.toInt(), isStreak = false, breaksId = streakId)
        val sweetsId = insertHabit("🍬", "Sweets", 0xFF4CAF50.toInt(), isStreak = false, breaksId = streakId)
        val junkId = insertHabit("🍟", "Junk", 0xFF9C27B0.toInt(), isStreak = false, breaksId = streakId)

        migrateLogs("STREAK", streakId)
        migrateLogs("DOOMSCROLLING", doomscrollingId)
        migrateLogs("SWEETS", sweetsId)
        migrateLogs("JUNK", junkId)
    }
}

/** Backfills custom_habit_checkins from the old habit_logs "_CHECKED_IN_" sentinel rows, so a
 * date that was already answered before the habit refactor doesn't show the daily check-in
 * prompt again — purely additive, touches no habit/streak data. */
private val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "INSERT OR IGNORE INTO custom_habit_checkins (dateEpochDay) " +
                "SELECT DISTINCT dateEpochDay FROM habit_logs WHERE habit = '_CHECKED_IN_'",
        )
    }
}

/** Adds recurrence support to events: an interval in days for auto-advancing recurring
 * events/reminders (see EventRepository.rollForwardRecurringEvents), a days-before lead time for
 * reminders (superseding the old same-day-only [CalendarEvent.reminderEnabled] flag, which is
 * left in place untouched), and a pause flag. Purely additive — existing one-off events keep
 * working exactly as before with these columns defaulting to "not recurring". */
private val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN repeatIntervalDays INTEGER DEFAULT NULL")
        db.execSQL("ALTER TABLE events ADD COLUMN reminderDaysBefore INTEGER DEFAULT NULL")
        db.execSQL("ALTER TABLE events ADD COLUMN isRecurringPaused INTEGER NOT NULL DEFAULT 0")
    }
}

/** Adds a per-habit Information display style independent from [CustomHabit.isStreakHabit] —
 * "Streak" only ever applies to the one habit flagged as the streak habit, so existing rows are
 * backfilled to STREAK there and LAST_TIME everywhere else, preserving exactly what Information
 * already showed for every habit before this column existed. */
private val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE custom_habits ADD COLUMN displayType TEXT NOT NULL DEFAULT 'LAST_TIME'")
        db.execSQL("UPDATE custom_habits SET displayType = 'STREAK' WHERE isStreakHabit = 1")
    }
}

/** Lets a habit combine several Information values at once (e.g. Streak showing both Streak and
 * Total) instead of picking exactly one — adds displayValues (a comma-separated set) alongside
 * the old single-choice displayType column, which is left in place untouched for schema
 * compatibility. Backfills displayValues from the existing isStreakHabit/displayType so every
 * habit's Information line renders identically to how it did before this column existed. */
private val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE custom_habits ADD COLUMN displayValues TEXT NOT NULL DEFAULT 'LAST_TIME'")
        db.execSQL("UPDATE custom_habits SET displayValues = 'TOTAL' WHERE displayType = 'TOTAL'")
        db.execSQL("UPDATE custom_habits SET displayValues = 'LAST_DATE' WHERE displayType = 'LAST_DATE'")
        db.execSQL("UPDATE custom_habits SET displayValues = 'LAST_TIME,TOTAL' WHERE displayType = 'LAST_TIME_AND_TOTAL'")
        db.execSQL("UPDATE custom_habits SET displayValues = 'STREAK' WHERE isStreakHabit = 1")
    }
}

/**
 * One-time historical synchronisation, run once when the app updates to this version. Before
 * this, an unrecorded day was shown blue and counted toward streaks purely via a computed
 * overlay (StreakBackfill.kt) that never wrote to the database — so a blue dot didn't always mean
 * a real Streak row existed, and Total/the AI prompt (which only ever counted real rows) didn't
 * match what the Calendar displayed. This migration closes that gap once and for all: every date
 * from the earliest ever tracked up to today that has no explicit habit logged gets a genuine
 * Streak row inserted, so the Calendar dot and the habit record are the exact same thing from here
 * on for all historical data. Idempotent — only inserts where no row exists for that date yet, so
 * re-running it (or upgrading a device that already ran it) is a no-op. Does not affect future
 * days: recording still only ever happens from an explicit tap, exactly as before.
 */
private val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val streakId = db.query("SELECT id FROM custom_habits WHERE isStreakHabit = 1 LIMIT 1").use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else null
        } ?: return

        val trackedStartEpoch = db.query(
            "SELECT MIN(epochDay) FROM (" +
                "SELECT dateEpochDay AS epochDay FROM custom_habit_logs " +
                "UNION SELECT dateEpochDay AS epochDay FROM custom_habit_checkins" +
                ")",
        ).use { cursor -> if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null } ?: return

        val todayEpoch = LocalDate.now().toEpochDay()

        var day = trackedStartEpoch
        while (day <= todayEpoch) {
            db.execSQL(
                "INSERT OR IGNORE INTO custom_habit_logs (dateEpochDay, habitId) " +
                    "SELECT ?, ? WHERE NOT EXISTS (SELECT 1 FROM custom_habit_logs WHERE dateEpochDay = ?)",
                arrayOf<Any?>(day, streakId, day),
            )
            day += 1
        }
    }
}

/** Adds an optional end time alongside the existing start time, so an event can span a range
 * (e.g. 09:00–10:30) rather than just a single instant. Defaults to NO_TIME_MINUTE (-1) for every
 * existing row, meaning "no end time" — identical to how they already behaved. */
private val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN endMinuteOfDay INTEGER NOT NULL DEFAULT -1")
    }
}

/**
 * Adds the Programme system for the redesigned dedicated Gym section: programmes (a named split
 * like "Push / Pull / Legs"), programme_days (its ordered rotation of workout days) and
 * programme_exercises (each day's planned exercises — target sets/reps/rest). Also extends the
 * existing workout tables: workout_sessions gets durationSeconds (the in-session stopwatch
 * result) and programmeDayId (which scheduled day a session fulfilled, for "already done today"
 * detection and rotation advancement); workout_entries gets setLog, a structured
 * "weight×reps,weight×reps,..." record of what was actually performed per set, used for the
 * previous-performance lookup and progressive-overload suggestion. All additive — existing
 * sessions/entries keep working exactly as before with these new columns blank/null.
 */
private val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE workout_sessions ADD COLUMN durationSeconds INTEGER DEFAULT NULL")
        db.execSQL("ALTER TABLE workout_sessions ADD COLUMN programmeDayId INTEGER DEFAULT NULL")
        db.execSQL("ALTER TABLE workout_entries ADD COLUMN setLog TEXT NOT NULL DEFAULT ''")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `programmes` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, " +
                "`isActive` INTEGER NOT NULL, " +
                "`currentDayIndex` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `programme_days` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`programmeId` INTEGER NOT NULL, " +
                "`orderIndex` INTEGER NOT NULL, " +
                "`label` TEXT NOT NULL, " +
                "FOREIGN KEY(`programmeId`) REFERENCES `programmes`(`id`) ON DELETE CASCADE)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_programme_days_programmeId` ON `programme_days` (`programmeId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `programme_exercises` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`programmeDayId` INTEGER NOT NULL, " +
                "`orderIndex` INTEGER NOT NULL, " +
                "`name` TEXT NOT NULL, " +
                "`targetSets` INTEGER NOT NULL, " +
                "`targetReps` INTEGER NOT NULL, " +
                "`restSeconds` INTEGER NOT NULL, " +
                "FOREIGN KEY(`programmeDayId`) REFERENCES `programme_days`(`id`) ON DELETE CASCADE)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_programme_exercises_programmeDayId` ON `programme_exercises` (`programmeDayId`)",
        )
    }
}

/**
 * Restructures the Gym section around a scrollable programme timeline instead of a single
 * completion-driven "today" pointer: programme_days gets a kind (Strength/Rest/Run) so Rest and
 * Run occupy real slots in the rotation, scheduled_workouts materialises dated future slots so
 * they're visible ahead of time ("Continue Programme" appends more), run_sessions holds run stats
 * separately from strength exercise rows, and daily_routines/_exercises/_logs hold the recurring
 * Daily Morning Mobility routine (defined once, logged per day, not duplicated every day). All
 * additive — existing programmes/sessions/entries are untouched, days default to kind='STRENGTH'.
 */
private val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE programme_days ADD COLUMN kind TEXT NOT NULL DEFAULT 'STRENGTH'")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `scheduled_workouts` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`programmeId` INTEGER NOT NULL, " +
                "`programmeDayId` INTEGER NOT NULL, " +
                "`dateEpochDay` INTEGER NOT NULL, " +
                "`sessionId` INTEGER DEFAULT NULL, " +
                "FOREIGN KEY(`programmeId`) REFERENCES `programmes`(`id`) ON DELETE CASCADE, " +
                "FOREIGN KEY(`programmeDayId`) REFERENCES `programme_days`(`id`) ON DELETE CASCADE)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_workouts_programmeId` ON `scheduled_workouts` (`programmeId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_workouts_programmeDayId` ON `scheduled_workouts` (`programmeDayId`)")
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_scheduled_workouts_programmeId_dateEpochDay` " +
                "ON `scheduled_workouts` (`programmeId`, `dateEpochDay`)",
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `run_sessions` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`sessionId` INTEGER NOT NULL, " +
                "`distance` TEXT NOT NULL, `movingTime` TEXT NOT NULL, `elapsedTime` TEXT NOT NULL, " +
                "`avgPace` TEXT NOT NULL, `split400m` TEXT NOT NULL, `splitHalfMile` TEXT NOT NULL, " +
                "`split1km` TEXT NOT NULL, `split1Mile` TEXT NOT NULL, `elevationGain` TEXT NOT NULL, " +
                "`maxSpeed` TEXT NOT NULL, `notes` TEXT NOT NULL, " +
                "FOREIGN KEY(`sessionId`) REFERENCES `workout_sessions`(`id`) ON DELETE CASCADE)",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_run_sessions_sessionId` ON `run_sessions` (`sessionId`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `daily_routines` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `daily_routine_exercises` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`routineId` INTEGER NOT NULL, " +
                "`orderIndex` INTEGER NOT NULL, " +
                "`name` TEXT NOT NULL, " +
                "`prescription` TEXT NOT NULL, " +
                "FOREIGN KEY(`routineId`) REFERENCES `daily_routines`(`id`) ON DELETE CASCADE)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_daily_routine_exercises_routineId` ON `daily_routine_exercises` (`routineId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `daily_routine_logs` (" +
                "`dateEpochDay` INTEGER NOT NULL, " +
                "`routineId` INTEGER NOT NULL, " +
                "PRIMARY KEY(`dateEpochDay`, `routineId`), " +
                "FOREIGN KEY(`routineId`) REFERENCES `daily_routines`(`id`) ON DELETE CASCADE)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_daily_routine_logs_routineId` ON `daily_routine_logs` (`routineId`)")
    }
}

/** Adds the Dreams section's own table — a standalone journal entirely independent of every other
 * feature (no foreign keys in or out, no other migration or DAO ever touches it). Purely additive.
 */
private val MIGRATION_15_16 = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `dreams` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`dateEpochDay` INTEGER NOT NULL, " +
                "`recordedTime` INTEGER NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`description` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_dreams_dateEpochDay` ON `dreams` (`dateEpochDay`)")
    }
}

/**
 * Replaces the fixed LAST_2_WEEKS/LAST_90_DAYS display values with a user-configurable goal
 * system: a habit can now combine any number of goal durations (7/14/30/60/90/custom days) instead
 * of being limited to exactly 14 or 90 — see [HabitDisplayValue.GOAL_PROGRESS]/
 * [CustomHabit.goalDurationsDays]. Adds goalDurationsDays (comma-separated) and backfills it (plus
 * swaps the old tokens for GOAL_PROGRESS in displayValues) from any habit that already had
 * LAST_2_WEEKS/LAST_90_DAYS selected, so existing habits keep showing the same goals they had
 * before this migration — a habit with both becomes a habit with two goals (14 and 90).
 */
private val MIGRATION_16_17 = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE custom_habits ADD COLUMN goalDurationsDays TEXT NOT NULL DEFAULT ''")
        db.execSQL(
            "UPDATE custom_habits SET goalDurationsDays = '14,90' " +
                "WHERE displayValues LIKE '%LAST_2_WEEKS%' AND displayValues LIKE '%LAST_90_DAYS%'",
        )
        db.execSQL(
            "UPDATE custom_habits SET goalDurationsDays = '14' " +
                "WHERE displayValues LIKE '%LAST_2_WEEKS%' AND displayValues NOT LIKE '%LAST_90_DAYS%'",
        )
        db.execSQL(
            "UPDATE custom_habits SET goalDurationsDays = '90' " +
                "WHERE displayValues LIKE '%LAST_90_DAYS%' AND displayValues NOT LIKE '%LAST_2_WEEKS%'",
        )
        db.execSQL(
            "UPDATE custom_habits SET displayValues = " +
                "REPLACE(REPLACE(displayValues, 'LAST_2_WEEKS', 'GOAL_PROGRESS'), 'LAST_90_DAYS', 'GOAL_PROGRESS')",
        )
    }
}

/** Adds the standalone recurring Tasks system (separate from events and habits — see
 * RecurringTask.kt's doc comment): recurring_tasks holds each task's schedule/reminder/notes,
 * recurring_task_completions logs every time it was completed. Purely additive — no existing
 * table is touched. */
private val MIGRATION_17_18 = object : Migration(17, 18) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `recurring_tasks` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, " +
                "`startDateEpochDay` INTEGER NOT NULL, " +
                "`nextDueDateEpochDay` INTEGER NOT NULL, " +
                "`repeatInterval` INTEGER NOT NULL, " +
                "`repeatUnit` TEXT NOT NULL, " +
                "`reminderDaysBefore` INTEGER DEFAULT NULL, " +
                "`reminderTimeMinuteOfDay` INTEGER NOT NULL DEFAULT -1, " +
                "`notes` TEXT NOT NULL DEFAULT '', " +
                "`lastCompletedDateEpochDay` INTEGER DEFAULT NULL, " +
                "`isActive` INTEGER NOT NULL DEFAULT 1)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `recurring_task_completions` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`taskId` INTEGER NOT NULL, " +
                "`completedDateEpochDay` INTEGER NOT NULL, " +
                "FOREIGN KEY(`taskId`) REFERENCES `recurring_tasks`(`id`) ON DELETE CASCADE)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_recurring_task_completions_taskId` ON `recurring_task_completions` (`taskId`)",
        )
    }
}

/**
 * Adds the fields the Tasks section's new "Completed ▾" history needs per occurrence (see
 * RecurringTaskCompletion.kt): dueDateEpochDay (what the task was due on when that specific
 * occurrence was completed, so the history can show early/on-time/late without that judgement
 * drifting as the task keeps recurring) and completedTimeMinuteOfDay (the wall-clock time, where
 * known). Existing rows predate both: dueDateEpochDay backfills to that row's own
 * completedDateEpochDay (the closest available approximation — reads as "on time" rather than
 * guessing a wrong due date) and completedTimeMinuteOfDay defaults to NO_TIME_MINUTE (-1),
 * rendering as "time not recorded" for that older history.
 */
private val MIGRATION_18_19 = object : Migration(18, 19) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE recurring_task_completions ADD COLUMN dueDateEpochDay INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE recurring_task_completions ADD COLUMN completedTimeMinuteOfDay INTEGER NOT NULL DEFAULT -1")
        db.execSQL("UPDATE recurring_task_completions SET dueDateEpochDay = completedDateEpochDay WHERE dueDateEpochDay = 0")
    }
}

/** Adds the standalone Habit Notes table (see HabitNote.kt) — one optional free-text row per
 * habit, entirely independent of [CustomHabit] itself (renaming/recolouring/re-emoji-ing a habit
 * or creating a new one never touches this table; only deleting one cascades, via the foreign
 * key). Purely additive. */
private val MIGRATION_19_20 = object : Migration(19, 20) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `habit_notes` (" +
                "`habitId` INTEGER PRIMARY KEY NOT NULL, " +
                "`text` TEXT NOT NULL DEFAULT '', " +
                "FOREIGN KEY(`habitId`) REFERENCES `custom_habits`(`id`) ON DELETE CASCADE)",
        )
    }
}

/** Adds [HabitNote.selected] — Habit Notes' own "Select Habits" picker, independent of
 * [CustomHabit.showInInformation]. Existing rows (every one predates this picker) default to not
 * selected; any note text already written is left untouched and reappears the moment that habit
 * is selected again. */
private val MIGRATION_20_21 = object : Migration(20, 21) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE habit_notes ADD COLUMN selected INTEGER NOT NULL DEFAULT 0")
    }
}

/** Adds [RecurringTask.preferredWeekday] — an explicit "this should always land on a Monday"
 * anchor for weekly tasks, rather than that only ever being implicit in whatever date the task
 * happened to start on. Purely additive; existing tasks default to null (no explicit anchor),
 * which behaves exactly as before. */
private val MIGRATION_21_22 = object : Migration(21, 22) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE recurring_tasks ADD COLUMN preferredWeekday INTEGER DEFAULT NULL")
    }
}

/** Adds the dream_draft table backing Record Dream's "leave the page and come back" draft (page
 * 2.2). A single fixed-id row, so this is just a plain CREATE TABLE — no data to migrate from
 * anywhere else. Superseded by [MIGRATION_23_24], which folds drafts into the `dreams` table
 * itself via [DreamStatus] and drops this table again. */
private val MIGRATION_22_23 = object : Migration(22, 23) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS dream_draft (id INTEGER NOT NULL PRIMARY KEY, title TEXT NOT NULL, description TEXT NOT NULL, dateEpochDay INTEGER NOT NULL)",
        )
    }
}

/** Adds [Dream.status] and retires the short-lived separate dream_draft table (MIGRATION_22_23) —
 * a draft is now just a normal row in `dreams` with status='DRAFT', which is what lets an
 * in-progress draft and an existing saved dream share the exact same "editing a real row" code
 * path in Record Dream. Any draft that was mid-write in the old table is carried over as a real
 * DRAFT-status dream row rather than silently lost; a blank leftover row (nothing ever typed) is
 * simply skipped. Existing dreams default to 'SAVED', preserving current behaviour exactly. */
private val MIGRATION_23_24 = object : Migration(23, 24) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE dreams ADD COLUMN status TEXT NOT NULL DEFAULT 'SAVED'")
        db.execSQL(
            "INSERT INTO dreams (dateEpochDay, recordedTime, title, description, createdAt, updatedAt, status) " +
                "SELECT dateEpochDay, CAST(strftime('%s','now') AS INTEGER) * 1000, title, description, " +
                "CAST(strftime('%s','now') AS INTEGER) * 1000, CAST(strftime('%s','now') AS INTEGER) * 1000, 'DRAFT' " +
                "FROM dream_draft WHERE trim(title) != '' OR trim(description) != ''",
        )
        db.execSQL("DROP TABLE dream_draft")
    }
}

/** Adds [CustomHabit.customPeriodDays] backing [HabitDisplayValue.CUSTOM_PERIOD_TOTAL] (page 0.3's
 * new Monthly/2-Month/Custom Period Total display options). Purely additive — the three new
 * [HabitDisplayValue] entries themselves need no schema change since [CustomHabit.displayValues]
 * is already a free-form comma-joined TEXT column (see Converters). Existing habits default to a
 * 30-day window, matching the picker's own default. */
private val MIGRATION_24_25 = object : Migration(24, 25) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE custom_habits ADD COLUMN customPeriodDays INTEGER NOT NULL DEFAULT 30")
    }
}

/** Adds [CustomHabit.linkedToCalendar] (Edit Habit's new "Calendar Linking" setting). Defaults to
 * true (1) for every existing habit, preserving today's calendar-dot rendering exactly — this is
 * a pure opt-out added later, never something existing installs need migrating into. */
private val MIGRATION_25_26 = object : Migration(25, 26) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE custom_habits ADD COLUMN linkedToCalendar INTEGER NOT NULL DEFAULT 1")
    }
}

/** Simplifies Total (now configurable by period: [CustomHabit.totalPeriodMonths], null = All Time)
 * and Goal Progress (now a single [CustomHabit.goalDurationDays] with a [GoalStartMode] rather than
 * a list of durations) — see page 0.10's "simplify Information Display" spec. [goalDurationDays]
 * carries over the first entry of the old goalDurationsDays list where one exists (best-effort —
 * SQLite string splitting, not a full parse), so a habit that already had a goal configured keeps
 * roughly the same duration instead of silently resetting to the picker's own default; a habit
 * with none defaults to 90. [goalStartMode] defaults to LAST_RECORDED for every existing habit,
 * which is exactly the elapsed-days calculation Break Goal habits already used, so nobody's
 * existing Goal Progress changes until they explicitly reconfigure it. The old
 * customPeriodDays/goalDurationsDays columns and the three retired HabitDisplayValue entries are
 * left in place (unused) rather than dropped — same "deprecate, don't delete" convention as
 * displayType elsewhere in this file. */
private val MIGRATION_26_27 = object : Migration(26, 27) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE custom_habits ADD COLUMN totalPeriodMonths INTEGER DEFAULT NULL")
        db.execSQL("ALTER TABLE custom_habits ADD COLUMN goalDurationDays INTEGER NOT NULL DEFAULT 90")
        db.execSQL("ALTER TABLE custom_habits ADD COLUMN goalStartMode TEXT NOT NULL DEFAULT 'LAST_RECORDED'")
        db.execSQL("ALTER TABLE custom_habits ADD COLUMN goalStartDateEpochDay INTEGER DEFAULT NULL")
        db.execSQL(
            "UPDATE custom_habits SET goalDurationDays = " +
                "CAST(substr(goalDurationsDays || ',', 1, instr(goalDurationsDays || ',', ',') - 1) AS INTEGER) " +
                "WHERE goalDurationsDays IS NOT NULL AND trim(goalDurationsDays) != ''",
        )
    }
}

/** Decouples Goal Progress from the Streak *display* checkbox (page 0.10's "Goal must work
 * independently from Streak" fix) and adds a real, independently-tracked
 * [CustomHabit.goalCompletionDateEpochDay] target date (needed for the new "Until d MMMM yyyy"
 * text and the overdue check — see [GoalStartMode] and [goalDisplaySegment] in HabitDisplayLine.kt).
 * The previous design branched Goal's elapsed-day calculation on [CustomHabit.isStreakHabit], which
 * is the SAME field the Streak checkbox writes to — so unchecking Streak on a streak-tracked habit
 * silently switched Goal Progress onto the wrong calculation (days-since-last-recorded instead of
 * the actual streak). Adding [GoalStartMode.CURRENT_STREAK] as its own explicit, independent choice
 * fixes this: every existing habit with isStreakHabit=1 is migrated onto it, which reproduces
 * exactly the elapsed-day number the old isStreakHabit branch already computed, so nobody's
 * existing Goal Progress changes as a result of this migration itself — only as a result of the bug
 * it fixes going forward. */
private val MIGRATION_27_28 = object : Migration(27, 28) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE custom_habits ADD COLUMN goalCompletionDateEpochDay INTEGER DEFAULT NULL")
        db.execSQL("UPDATE custom_habits SET goalStartMode = 'CURRENT_STREAK' WHERE isStreakHabit = 1")
    }
}

/** Merges the Events and Tasks sections of page 0.3 into one combined "Upcoming" section (see
 * UpcomingItem.kt/UpcomingSection.kt) — Events gain the same completion-tracking Tasks already had
 * ([CalendarEvent.completed], the new event_completions table, mirroring
 * [RecurringTaskCompletion]) so both can share one checkbox-driven, chronologically-sorted list and
 * one History. Both entities also gain an optional [showDaysBefore] visibility window, defaulting
 * to null (always show, exactly today's unfiltered behaviour) for every existing row — purely
 * opt-in going forward, never retroactively hiding anything that was already visible. Existing
 * events default to completed=0 (nothing already-scheduled is silently marked done). */
private val MIGRATION_28_29 = object : Migration(28, 29) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN completed INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE events ADD COLUMN showDaysBefore INTEGER DEFAULT NULL")
        db.execSQL("ALTER TABLE recurring_tasks ADD COLUMN showDaysBefore INTEGER DEFAULT NULL")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS event_completions (" +
                "id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, " +
                "eventId INTEGER NOT NULL, " +
                "completedDateEpochDay INTEGER NOT NULL, " +
                "dueDateEpochDay INTEGER NOT NULL, " +
                "completedTimeMinuteOfDay INTEGER NOT NULL, " +
                "FOREIGN KEY(eventId) REFERENCES events(id) ON DELETE CASCADE)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_event_completions_eventId ON event_completions(eventId)")
    }
}

@Database(
    entities = [
        CalendarEvent::class,
        WorkoutSession::class,
        WorkoutEntry::class,
        CustomHabit::class,
        CustomHabitLog::class,
        CustomHabitCheckIn::class,
        WorkoutProgramme::class,
        ProgrammeDay::class,
        ProgrammeExercise::class,
        ScheduledWorkout::class,
        RunSession::class,
        DailyRoutine::class,
        DailyRoutineExercise::class,
        DailyRoutineLog::class,
        Dream::class,
        RecurringTask::class,
        RecurringTaskCompletion::class,
        HabitNote::class,
        CalendarEventCompletion::class,
    ],
    version = 29,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun eventDao(): EventDao
    abstract fun gymDao(): GymDao
    abstract fun customHabitDao(): CustomHabitDao
    abstract fun dreamDao(): DreamDao
    abstract fun recurringTaskDao(): RecurringTaskDao
    abstract fun habitNoteDao(): HabitNoteDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "a2.db",
                ).addMigrations(
                    MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9,
                    MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13,
                    MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17,
                    MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21,
                    MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25,
                    MIGRATION_25_26, MIGRATION_26_27, MIGRATION_27_28, MIGRATION_28_29,
                )
                    .fallbackToDestructiveMigration(true)
                    .build().also { instance = it }
            }
    }
}
