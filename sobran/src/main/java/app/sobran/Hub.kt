package app.sobran

import android.content.Context
import app.sobran.data.Repo
import app.sobran.data.Store
import app.sobran.data.belongsTo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * The one copy of the data for the whole app process, shared by the phone UI
 * and the PC server, so a change from either side shows up on the other.
 */
object Hub {
    private lateinit var repoRef: Repo
    lateinit var state: MutableStateFlow<Store>
        private set
    private val lock = Object()
    @Volatile var version: Long = 0L
        private set
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var saveJob: Job? = null
    private var appCtx: Context? = null

    @Synchronized
    fun init(ctx: Context) {
        if (appCtx == null) appCtx = ctx.applicationContext
        if (!::repoRef.isInitialized) {
            val buildDefault = ctx.getString(R.string.default_lang)
            app.sobran.data.I18n.en = buildDefault == "en"
            repoRef = Repo(ctx.applicationContext)
            val loaded = repoRef.load()
            if (loaded.settings.language.isNotBlank()) app.sobran.data.I18n.en = loaded.settings.language == "en"
            // built-in sections and names follow the chosen language (fixes data saved before this was automatic)
            val fixed = app.sobran.data.LangSwap.apply(loaded, app.sobran.data.I18n.en)
            state = MutableStateFlow(fixed)
            if (fixed != loaded) repoRef.save(fixed)
            if (app.sobran.data.personalUltra) { expireTimer(System.currentTimeMillis()); watchMidnight() }
        }
    }

    /** The current date; screens watch it so that a phone left open turns the page at midnight. */
    val today = MutableStateFlow(java.time.LocalDate.now().toString())

    /** A new day starts with empty timers, also when the app stays open over midnight. */
    fun newDay() {
        today.value = java.time.LocalDate.now().toString()
        if (app.sobran.data.personalUltra) expireTimer(System.currentTimeMillis())
    }

    private fun watchMidnight() {
        scope.launch {
            while (true) {
                val now = java.time.ZonedDateTime.now()
                val left = java.time.Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(now.zone)).toMillis()
                delay((left + 200).coerceIn(200, 10 * 60_000L)) // short steps: the clock of delay() stands still while the phone sleeps
                newDay()
            }
        }
    }

    fun expireTimer(now: Long) {
        synchronized(lock) {
            val t = state.value.tracker.timer ?: return
            if (t.belongsTo(now)) return
            update { it.copy(tracker = it.tracker.copy(timer = null)) }
            appCtx?.let { TimerNotice.clear(it); TaskAlarm.cancel(it) }
        }
    }

    fun repo(): Repo = repoRef

    fun update(f: (Store) -> Store) {
        synchronized(lock) {
            state.value = f(state.value)
            version++
            lock.notifyAll()
        }
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(400)
            repoRef.save(state.value)
        }
        appCtx?.let { app.sobran.ultra.UltraHooks.storeChanged(it) } // Ultra: refresh the home-screen widget
    }

    fun flush() {
        saveJob?.cancel()
        val snapshot = state.value
        scope.launch { repoRef.save(snapshot) }
    }

    /** Waits until the data changes after [since], or until [timeoutMs] passes. Returns the current version. */
    fun waitForChange(since: Long, timeoutMs: Long): Long {
        synchronized(lock) {
            val end = System.currentTimeMillis() + timeoutMs
            while (version <= since) {
                val left = end - System.currentTimeMillis()
                if (left <= 0) break
                lock.wait(left)
            }
            return version
        }
    }
}
