package com.example.a2.link

import android.content.Context
import com.example.a2.care.CareRepository
import com.example.a2.data.AppDatabase
import com.example.a2.data.CustomHabitRepository
import com.example.a2.data.DesktopLinkSettingsRepository
import com.example.a2.data.DreamRepository
import com.example.a2.data.EventRepository
import com.example.a2.data.RecurringTaskRepository
import java.time.LocalDate
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class DesktopLinkUiState(
    val running: Boolean = false,
    val port: Int = LINK_DEFAULT_PORT,
    val addresses: List<String> = emptyList(),
    val error: String? = null,
    val lastSync: LinkServerEvent.Synced? = null,
    val lastRejected: LinkServerEvent.Rejected? = null,
    val lastDreamSaved: LinkServerEvent.DreamSaved? = null,
    val lastEdit: LinkServerEvent.EditApplied? = null,
    val rejectedCount: Int = 0,
    /** When this phone last told the PC it is here (see LinkAnnouncer), or null if it hasn't since the app started. */
    val lastHelloAtMillis: Long? = null,
)

/**
 * Owns the one [DesktopLinkServer] of the app, for the whole process, so it no longer depends on a
 * screen being open. The server runs for as long as at least one owner wants it:
 *  - [SERVICE_OWNER] — the always-on foreground service ([DesktopLinkService]), which keeps the link
 *    available to the desktop app whenever the phone is on the home Wi-Fi,
 *  - [SCREEN_OWNER] — the Desktop link page, which also starts it while it is open (so the page works
 *    even with the always-on switch turned off),
 *  - [APP_OWNER] — the app itself, for as long as it is on the screen (2026-11-27): while the user is looking at Mimi the PC can always reach it,
 *    whatever page is open and whether or not the always-on switch is on, and
 *  - [CHECK_IN_OWNER] — the phone's regular check-in on the Wi-Fi (see [LinkCheckIn]), which brings the link up for a few seconds, no notification needed.
 * When the last owner lets go the server stops and nothing listens any more.
 *
 * Whenever the server comes up, and at the moments [announce] is called for, the phone also tells the PC it is here (see [LinkAnnouncer]): the PC then
 * asks for the data at once instead of knocking on a phone that may be asleep.
 */
object DesktopLinkHost {
    const val SERVICE_OWNER = "service"
    const val SCREEN_OWNER = "screen"
    const val APP_OWNER = "app"
    const val CHECK_IN_OWNER = "check-in"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { encodeDefaults = true }
    private val _state = MutableStateFlow(DesktopLinkUiState())
    val state: StateFlow<DesktopLinkUiState> = _state.asStateFlow()

    private val owners = mutableSetOf<String>()
    private var server: DesktopLinkServer? = null
    @Volatile private var appContext: Context? = null
    @Volatile private var announcer: LinkAnnouncer? = null

    @Synchronized
    fun acquire(context: Context, owner: String) {
        appContext = context.applicationContext
        owners += owner
        if (server == null) startServer(context.applicationContext)
    }

    /** True while the server is listening (whoever asked for it). */
    fun isRunning(): Boolean = _state.value.running

    /**
     * Tells the PC this phone is here (see [LinkAnnouncer]) — off the calling thread, and never throwing. Called when the server comes up, the app
     * opens, the screen turns on, the Wi-Fi changes and at the regular check-in; hellos that come too close together count as one unless [force].
     */
    fun announce(context: Context, force: Boolean = false) {
        val appCtx = context.applicationContext
        scope.launch {
            runCatching {
                val settings = DesktopLinkSettingsRepository.getInstance(appCtx)
                val tell = announcer ?: LinkAnnouncer(
                    pairingKey = { settings.pairingKey.value },
                    serverPort = { _state.value.takeIf { it.running }?.port },
                    knownPcs = { settings.knownPcs.addresses() },
                ).also { announcer = it }
                if (tell.announce(force) > 0) _state.update { it.copy(lastHelloAtMillis = tell.lastAnnouncedAtMillis) }
            }
        }
    }

    @Synchronized
    fun release(owner: String) {
        owners -= owner
        if (owners.isEmpty()) stopServer()
    }

    /** Re-reads the Wi-Fi address (it can change while the link is running). */
    fun refreshAddresses() {
        _state.update { it.copy(addresses = localNetworkAddresses()) }
    }

    private fun startServer(context: Context) {
        val settings = DesktopLinkSettingsRepository.getInstance(context)
        val snapshotBuilder = DesktopLinkSnapshotBuilder(context)
        // Normally the default port; if something else holds it, step up a few ports and show the
        // one actually used (the screen always displays the full address).
        for (port in LINK_DEFAULT_PORT..LINK_DEFAULT_PORT + 9) {
            val candidate = DesktopLinkServer(
                pairingKey = { settings.pairingKey.value },
                snapshotJson = { json.encodeToString(snapshotBuilder.build()) },
                saveDream = { edit -> saveDreamFromDesktop(context, edit) },
                applyEdit = { path, body -> applyEditFromDesktop(context, path, body) },
                port = port,
                onEvent = ::onServerEvent,
            )
            try {
                val bound = candidate.start(scope)
                server = candidate
                _state.update { it.copy(running = true, port = bound, addresses = localNetworkAddresses(), error = null) }
                announce(context, force = true) // the server is up: tell the PC at once
                return
            } catch (_: IOException) {
                // port busy — try the next one
            }
        }
        _state.update { it.copy(running = false, error = "Couldn't start — no free port was available.") }
    }

    private fun stopServer() {
        server?.stop()
        server = null
        _state.update { it.copy(running = false) }
    }

    private fun onServerEvent(event: LinkServerEvent) {
        // A request that passed the key check came from this phone's PC: remember where it is, so the phone knows who to tell it is here.
        val pc = when (event) {
            is LinkServerEvent.Synced -> event.from
            is LinkServerEvent.DreamSaved -> event.from
            is LinkServerEvent.EditApplied -> event.from
            is LinkServerEvent.Rejected -> null
        }
        if (pc != null) appContext?.let { runCatching { DesktopLinkSettingsRepository.getInstance(it).knownPcs.remember(pc) } }
        _state.update {
            when (event) {
                is LinkServerEvent.Synced -> it.copy(lastSync = event)
                is LinkServerEvent.Rejected -> it.copy(lastRejected = event, rejectedCount = it.rejectedCount + 1)
                is LinkServerEvent.DreamSaved -> it.copy(lastDreamSaved = event)
                is LinkServerEvent.EditApplied -> it.copy(lastEdit = event)
            }
        }
    }

    /**
     * A habit, event or task asked for by the desktop — added, or (for an event or task it already holds) changed or deleted.
     * Each is first checked by the phone's own rules
     * ([decideHabitEdit], [decideNewEvent], [decideNewTask], [decideEventUpdate], [decideEventDelete], [decideTaskUpdate],
     * [decideTaskDelete]) and then written by the same repositories
     * the phone's screens use — a habit goes through [CustomHabitRepository.toggleHabitExclusive], the
     * very function a tap in the Log Habit panel calls, so the link rules behave identically. Returns
     * the plain JSON of a [LinkEditReply], or null for a path it doesn't know.
     */
    private suspend fun applyEditFromDesktop(context: Context, path: String, body: String): String? {
        val db = AppDatabase.getInstance(context)
        val changes = LinkChangeLog.getInstance(context)
        val reply: LinkEditReply = when (path) {
            "/v1/habit" -> {
                val edit = json.decodeFromString<LinkHabitEdit>(body)
                val repository = CustomHabitRepository(db.customHabitDao())
                when (val decision = decideHabitEdit(repository.allHabitsOnce(), edit)) {
                    is HabitEditDecision.Refuse -> LinkEditReply(ok = false, message = decision.message)
                    is HabitEditDecision.Apply -> {
                        val date = LocalDate.ofEpochDay(edit.dateEpochDay)
                        val current = db.customHabitDao().logsForDateFlow(edit.dateEpochDay).first().map { it.habitId }.toSet()
                        if ((decision.habit.id in current) != decision.logged) {
                            repository.toggleHabitExclusive(date, decision.habit, repository.allHabitsOnce(), current)
                        }
                        val now = db.customHabitDao().logsForDateFlow(edit.dateEpochDay).first().map { it.habitId }.sorted()
                        LinkEditReply(ok = true, dateEpochDay = edit.dateEpochDay, habitIds = now)
                    }
                }
            }
            "/v1/event" -> {
                val request = json.decodeFromString<LinkEventCreate>(body)
                if (request.requestId != null && changes.alreadyHandled(request.requestId)) {
                    LinkEditReply(ok = true, message = "Already added.") // the same add, sent again after its answer was lost
                } else when (val decision = decideNewEvent(request)) {
                    is NewEventDecision.Refuse -> LinkEditReply(ok = false, message = decision.message)
                    is NewEventDecision.Accept -> {
                        EventRepository(context, db.eventDao()).save(decision.event)
                        request.requestId?.let(changes::remember)
                        LinkEditReply(ok = true)
                    }
                }
            }
            "/v1/task" -> {
                val request = json.decodeFromString<LinkTaskCreate>(body)
                if (request.requestId != null && changes.alreadyHandled(request.requestId)) {
                    LinkEditReply(ok = true, message = "Already added.")
                } else when (val decision = decideNewTask(request)) {
                    is NewTaskDecision.Refuse -> LinkEditReply(ok = false, message = decision.message)
                    is NewTaskDecision.Accept -> {
                        RecurringTaskRepository(context, db.recurringTaskDao()).save(decision.task)
                        request.requestId?.let(changes::remember)
                        LinkEditReply(ok = true)
                    }
                }
            }
            "/v1/event/update" -> {
                val request = json.decodeFromString<LinkEventUpdate>(body)
                val current = db.eventDao().byId(request.id)
                val key = LinkChangeLog.eventKey(request.id)
                if (current != null && phoneChangedLater(changes.stampOf(key), request.madeAtMillis)) {
                    LinkEditReply(ok = false, message = CHANGED_ON_PHONE_LATER.format("event"))
                } else when (val decision = decideEventUpdate(current, request)) {
                    is EventUpdateDecision.Refuse -> LinkEditReply(ok = false, message = decision.message)
                    is EventUpdateDecision.Accept -> {
                        EventRepository(context, db.eventDao()).save(decision.event) // same row, so its reminder is rescheduled for the new date
                        if (request.madeAtMillis > 0) changes.touch(key, request.madeAtMillis) // dated when the change was made, not when it arrived
                        LinkEditReply(ok = true)
                    }
                }
            }
            "/v1/event/delete" -> {
                val request = json.decodeFromString<LinkEventDelete>(body)
                val current = db.eventDao().byId(request.id)
                if (current == null) {
                    LinkEditReply(ok = true, message = "Already deleted.") // deleted on the phone too: nothing left to do
                } else if (phoneChangedLater(changes.stampOf(LinkChangeLog.eventKey(request.id)), request.madeAtMillis)) {
                    LinkEditReply(ok = false, message = CHANGED_ON_PHONE_LATER.format("event"))
                } else when (val decision = decideEventDelete(current)) {
                    is EventDeleteDecision.Refuse -> LinkEditReply(ok = false, message = decision.message)
                    is EventDeleteDecision.Accept -> {
                        EventRepository(context, db.eventDao()).delete(decision.event) // what the Delete button of the event window calls
                        LinkEditReply(ok = true)
                    }
                }
            }
            "/v1/task/update" -> {
                val request = json.decodeFromString<LinkTaskUpdate>(body)
                val current = db.recurringTaskDao().allTasksOnce().firstOrNull { it.id == request.id }
                val key = LinkChangeLog.taskKey(request.id)
                if (current != null && phoneChangedLater(changes.stampOf(key), request.madeAtMillis)) {
                    LinkEditReply(ok = false, message = CHANGED_ON_PHONE_LATER.format("task"))
                } else when (val decision = decideTaskUpdate(current, request)) {
                    is TaskUpdateDecision.Refuse -> LinkEditReply(ok = false, message = decision.message)
                    is TaskUpdateDecision.Accept -> {
                        RecurringTaskRepository(context, db.recurringTaskDao()).save(decision.task)
                        if (request.madeAtMillis > 0) changes.touch(key, request.madeAtMillis)
                        LinkEditReply(ok = true)
                    }
                }
            }
            "/v1/task/delete" -> {
                val request = json.decodeFromString<LinkTaskDelete>(body)
                val current = db.recurringTaskDao().allTasksOnce().firstOrNull { it.id == request.id }
                if (current == null || !current.isActive) {
                    LinkEditReply(ok = true, message = "Already deleted.")
                } else if (phoneChangedLater(changes.stampOf(LinkChangeLog.taskKey(request.id)), request.madeAtMillis)) {
                    LinkEditReply(ok = false, message = CHANGED_ON_PHONE_LATER.format("task"))
                } else when (val decision = decideTaskDelete(current)) {
                    is TaskDeleteDecision.Refuse -> LinkEditReply(ok = false, message = decision.message)
                    is TaskDeleteDecision.Accept -> {
                        RecurringTaskRepository(context, db.recurringTaskDao()).setActive(decision.task, false) // switched off, as the phone's Delete does
                        LinkEditReply(ok = true)
                    }
                }
            }
            "/v1/care" -> {
                handleCareRequest(CareRepository.getInstance(context), json.decodeFromString<LinkCareRequest>(body))
            }
            else -> return null
        }
        return json.encodeToString(reply)
    }

    /**
     * A dream saved on the desktop. The phone decides ([decideDreamEdit]) and does the writing
     * itself, through the same [DreamRepository.save] the Record Dream screen uses — so it ends up
     * exactly as if it had been saved here — and answers with its own copy of the saved dream.
     */
    private suspend fun saveDreamFromDesktop(context: Context, edit: LinkDreamEdit): LinkDreamReply {
        val dao = AppDatabase.getInstance(context).dreamDao()
        val current = dao.byId(edit.id).first()
        return when (val decision = decideDreamEdit(current, edit)) {
            is DreamEditDecision.Refuse -> LinkDreamReply(ok = false, message = decision.message)
            is DreamEditDecision.Accept -> {
                DreamRepository(dao).save(decision.dream)
                val saved = dao.byId(edit.id).first()
                    ?: return LinkDreamReply(ok = false, message = "The dream couldn't be read back after saving.")
                LinkDreamReply(ok = true, dream = linkDream(saved))
            }
        }
    }
}
