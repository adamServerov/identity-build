package app.sobran

import app.sobran.data.L

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.sobran.data.Attachment
import app.sobran.data.Day
import app.sobran.data.I18n
import app.sobran.data.License
import app.sobran.data.Engine
import app.sobran.data.Habit
import app.sobran.data.Kind
import app.sobran.data.Logic
import app.sobran.data.Mission
import app.sobran.data.Place
import app.sobran.data.PlaceKind
import app.sobran.data.Rec
import app.sobran.data.Store
import app.sobran.data.TrackerSettings
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.FileInputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

// ---------- what the PC page receives ----------

@Serializable
data class DayOut(val date: String, val colour: String, val label: String, val why: String, val mission: String, val planned: Int? = null)

@Serializable
data class MissionOut(
    val id: String, val result: String, val resultKey: String, val first: String, val last: String,
    val green: Int, val blue: Int, val red: Int, val neutral: Int, val done: Int, val total: Int, val focusMin: Int,
)

@Serializable
data class AlertOut(val id: String, val title: String, val text: String, val overdue: Boolean)

@Serializable
data class RateOut(val habitId: String, val name: String, val last7: Double? = null, val prev7: Double? = null)

@Serializable
data class Computed(
    val today: String,
    val lang: String,
    val days: List<DayOut>,
    val missions: List<MissionOut>,
    val streak: Int,
    val best: Int,
    val balance7: Int? = null,
    val focusTotalMin: Int,
    val alerts: List<AlertOut>,
    val paths: Map<String, String>,
    val rates: List<RateOut>,
    val overall: Map<String, Int>,
    /** Pro features on (graph and Trajectory on the PC). */
    val pro: Boolean = true,
    val personalUltra: Boolean = BuildConfig.PERSONAL && BuildConfig.ULTRA,
)

@Serializable
data class StateOut(val version: Long, val store: Store, val computed: Computed)

/** Runs the PC version: a small web server on the phone, reachable from the same Wi-Fi. */
object PcServer {
    const val PORT = 8765
    private var server: WebServer? = null
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running
    private val _lastSeen = MutableStateFlow(0L)
    val lastSeen: StateFlow<Long> = _lastSeen
    var pin: String = ""
        private set

    // Paired computers keep their token across restarts, so a computer pairs once.
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("pc", Context.MODE_PRIVATE)
    fun tokens(ctx: Context): Set<String> = prefs(ctx).getStringSet("tokens", emptySet()) ?: emptySet()
    fun addToken(ctx: Context, t: String) { prefs(ctx).edit().putStringSet("tokens", tokens(ctx) + t).apply() }
    fun forgetComputers(ctx: Context) { prefs(ctx).edit().remove("tokens").apply(); _paired.value = 0 }
    private val _paired = MutableStateFlow(-1)
    val paired: StateFlow<Int> = _paired
    fun refreshPaired(ctx: Context) { _paired.value = tokens(ctx).size }
    fun deviceId(ctx: Context): String = prefs(ctx).getString("id", null) ?: UUID.randomUUID().toString().also { prefs(ctx).edit().putString("id", it).apply() }
    fun alwaysOn(ctx: Context) = prefs(ctx).getBoolean("always", false)
    fun setAlwaysOn(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("always", on).apply(); if (on) start(ctx) }

    fun start(ctx: Context) {
        if (server != null) return
        Hub.init(ctx)
        if (!app.sobran.data.License.full(Hub.state.value)) return   // free version: the PC version comes with Ultra
        pin = (100000 + SecureRandom().nextInt(900000)).toString()
        refreshPaired(ctx)
        val s = WebServer(ctx.applicationContext as Application, PORT) { _lastSeen.value = System.currentTimeMillis() }
        s.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
        server = s
        _running.value = true
        val intent = Intent(ctx, SyncService::class.java)
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(intent) else ctx.startService(intent)
    }

    fun stop(ctx: Context) {
        server?.stop()
        server = null
        _running.value = false
        ctx.stopService(Intent(ctx, SyncService::class.java))
    }

    fun addresses(): List<String> = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .map { "http://${it.hostAddress}:$PORT" }
    } catch (e: Exception) {
        emptyList()
    }
}

class SyncService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("sobran_pc", L("ПК-версия", "PC version"), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n: Notification = NotificationCompat.Builder(this, "sobran_pc")
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(L("ПК-версия включена", "PC version is on"))
            .setContentText((PcServer.addresses().firstOrNull() ?: L("Wi-Fi не найден", "No Wi-Fi")) + L(" · код ${PcServer.pin}", " · code ${PcServer.pin}"))
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, 7, n, type)
        return START_NOT_STICKY
    }
}

class WebServer(private val app: Application, port: Int, private val onSeen: () -> Unit) : NanoHTTPD(port) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val tokens = ConcurrentHashMap.newKeySet<String>().apply { addAll(PcServer.tokens(app)) }
    private val vm by lazy { AppVm(app) }

    private fun text(status: Response.Status, mime: String, body: String): Response =
        newFixedLengthResponse(status, mime, body).apply { addHeader("Cache-Control", "no-store") }

    private fun cors(r: Response): Response = r.apply {
        addHeader("Access-Control-Allow-Origin", "*")
        addHeader("Access-Control-Allow-Headers", "x-token, content-type, x-name")
        addHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
    }

    private fun ok(body: String) = text(Response.Status.OK, "application/json; charset=utf-8", body)
    private fun err(status: Response.Status, msg: String) = text(status, "application/json; charset=utf-8", "{\"error\":\"$msg\"}")

    private fun body(s: IHTTPSession): String {
        val len = s.headers["content-length"]?.toIntOrNull() ?: return ""
        val buf = ByteArray(len)
        var read = 0
        while (read < len) {
            val n = s.inputStream.read(buf, read, len - read)
            if (n < 0) break
            read += n
        }
        return String(buf, 0, read, Charsets.UTF_8)
    }

    private fun bytes(s: IHTTPSession): ByteArray {
        val len = s.headers["content-length"]?.toIntOrNull() ?: return ByteArray(0)
        val buf = ByteArray(len)
        var read = 0
        while (read < len) {
            val n = s.inputStream.read(buf, read, len - read)
            if (n < 0) break
            read += n
        }
        return buf
    }

    private fun authed(s: IHTTPSession): Boolean {
        val t = s.headers["x-token"] ?: s.parameters["t"]?.firstOrNull()
        return t != null && t in tokens
    }

    override fun serve(session: IHTTPSession): Response {
        return cors(try {
            if (session.method == Method.OPTIONS) text(Response.Status.OK, "text/plain", "") else route(session)
        } catch (e: Exception) {
            err(Response.Status.INTERNAL_ERROR, (e.message ?: "error").replace("\"", "'"))
        })
    }

    private fun route(s: IHTTPSession): Response {
        val uri = s.uri
        if (uri == "/" || uri == "/index.html") {
            val html = app.assets.open("pc/index.html").bufferedReader().use { it.readText() }
            return text(Response.Status.OK, "text/html; charset=utf-8", html)
        }
        if (uri == "/api/hello") {
            val name = (Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL).replace("\"", "'")
            return ok("{\"app\":\"sobran\",\"id\":\"${PcServer.deviceId(app)}\",\"name\":\"$name\",\"lang\":\"${if (I18n.en) "en" else "ru"}\",\"paired\":${authed(s)}}")
        }
        if (uri == "/api/login" && s.method == Method.POST) {
            val pin = json.parseToJsonElement(body(s)).jsonObject["pin"]?.jsonPrimitive?.content ?: ""
            if (pin != PcServer.pin) return err(Response.Status.UNAUTHORIZED, "wrong pin")
            val t = UUID.randomUUID().toString()
            tokens += t
            PcServer.addToken(app, t)
            PcServer.refreshPaired(app)
            return ok("{\"token\":\"$t\"}")
        }
        if (!authed(s)) return err(Response.Status.UNAUTHORIZED, "login")
        onSeen()
        return when {
            uri == "/api/state" -> {
                val since = s.parameters["since"]?.firstOrNull()?.toLongOrNull()
                if (since != null) Hub.waitForChange(since, 25_000)
                ok(json.encodeToString(StateOut.serializer(), state()))
            }
            uri == "/api/op" && s.method == Method.POST -> ok(op(body(s)).also { Hub.flush() }) // saved to disk right away
            uri.startsWith("/files/") -> file(uri.removePrefix("/files/"))
            uri == "/api/upload" && s.method == Method.POST -> upload(s).also { Hub.flush() }
            uri == "/api/backup" -> backup()
            else -> err(Response.Status.NOT_FOUND, "not found")
        }
    }

    private fun state(): StateOut {
        val store = Hub.state.value
        val version = Hub.version
        val eng = Engine(store)
        val days = eng.dates().map { d ->
            val r = eng.result(d)
            DayOut(d.toString(), r.final.name, r.final.ru, r.why, eng.missionFor(d)?.name ?: "", r.planned)
        }
        val missions = store.missions.map { m ->
            val st = eng.missionStats(m)
            MissionOut(m.id, st.result.ru, st.result.name, st.first.toString(), st.last.toString(), st.green, st.blue, st.red, st.neutral, st.done, st.total, st.focusMin)
        }
        val alerts = Logic.alerts(store).map { AlertOut(it.rec.id, Logic.displayTitle(it.rec), it.text, it.overdue) }
        val paths = store.places.associate { it.id to Logic.placePath(store, it.id) }
        val rates = eng.habitRates().map { RateOut(it.habit.id, it.habit.name, it.last7, it.prev7) }
        val computed = Computed(
            today = LocalDate.now().toString(),
            lang = if (I18n.en) "en" else "ru",
            days = days,
            missions = missions,
            streak = eng.streak(),
            best = eng.bestStreak(),
            balance7 = eng.latest?.let { eng.windowBalance(it) },
            focusTotalMin = store.days.sumOf { it.focusMin },
            alerts = alerts,
            paths = paths,
            rates = rates,
            overall = eng.overall(),
            pro = !BuildConfig.REQUIRE_LICENSE || License.pro(store),
            personalUltra = BuildConfig.PERSONAL && BuildConfig.ULTRA,
        )
        return StateOut(version, store, computed)
    }

    /** Applies one change sent by the PC page. */
    private fun op(text: String): String {
        val o: JsonObject = json.parseToJsonElement(text).jsonObject
        val name = o["op"]?.jsonPrimitive?.content ?: return "{\"error\":\"no op\"}"
        val v = o["value"]
        fun str(key: String): String? = (o[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
        var created = ""
        when (name) {
            "saveDay" -> json.decodeFromJsonElement(Day.serializer(), v!!).let { vm.saveDay(it, it.upd.takeIf { u -> u > 0 }) }
            "clearDay" -> vm.clearDay(str("date")!!)
            "saveRec" -> json.decodeFromJsonElement(Rec.serializer(), v!!).let { vm.save(it, it.upd.takeIf { u -> u > 0 }) }
            "newRec" -> created = vm.newRec(
                str("kind")?.let { k -> Kind.entries.firstOrNull { it.name == k } } ?: Kind.DOCUMENT,
                str("category") ?: "",
                str("placeId"),
            ).let { r -> str("title")?.takeIf { it.isNotBlank() }?.let { t -> r.copy(title = t).also { vm.save(it) } } ?: r }.id
            "deleteRec" -> vm.delete(str("id")!!)
            "link" -> vm.link(str("a")!!, str("b")!!)
            "unlink" -> vm.unlink(str("a")!!, str("b")!!)
            "recordPayment" -> created = vm.recordPayment(str("id")!!)?.id ?: ""
            "saveMission" -> json.decodeFromJsonElement(Mission.serializer(), v!!).let { vm.saveMission(it, it.upd.takeIf { u -> u > 0 }) }
            "newMission" -> created = vm.newMission().id
            "deleteMission" -> vm.deleteMission(str("id")!!)
            "savePlace" -> json.decodeFromJsonElement(Place.serializer(), v!!).let { vm.savePlace(it, it.upd.takeIf { u -> u > 0 }) }
            "addPlace" -> created = vm.addPlace(
                str("parentId"),
                str("kind")?.let { k -> PlaceKind.entries.firstOrNull { it.name == k } } ?: PlaceKind.OTHER,
            ).id
            "deletePlace" -> vm.deletePlace(str("id")!!)
            "setPlace" -> vm.setPlace(str("rec")!!, str("placeId"))
            "saveHabit" -> json.decodeFromJsonElement(Habit.serializer(), v!!).let { vm.saveHabit(it, it.upd.takeIf { u -> u > 0 }) }
            "newHabit" -> created = vm.newHabit().id
            "deleteHabit" -> vm.deleteHabit(str("id")!!)
            "setRules" -> vm.setRules(json.decodeFromJsonElement(ListSerializer(String.serializer()), v!!))
            "setTracker" -> vm.setTracker(json.decodeFromJsonElement(TrackerSettings.serializer(), v!!))
            "addCategory" -> vm.addCategory(str("name") ?: "")
            "setLanguage" -> vm.setLanguage(str("lang") ?: "")
            "timerStart" -> vm.timerStart(str("habit"), str("target")?.toIntOrNull(), str("at")?.toLongOrNull())
            "timerPause" -> vm.timerPause(str("at")?.toLongOrNull())
            "timerResume" -> vm.timerResume(str("at")?.toLongOrNull())
            "timerStop" -> vm.timerStop(str("at")?.toLongOrNull())
            "timerCancel" -> vm.timerCancel()
            else -> return "{\"error\":\"unknown op\"}"
        }
        return "{\"ok\":true,\"version\":${Hub.version},\"id\":\"$created\"}"
    }

    private fun file(rel: String): Response {
        val base = app.filesDir.canonicalFile
        val f = File(base, java.net.URLDecoder.decode(rel, "UTF-8")).canonicalFile
        if (!f.path.startsWith(base.path) || !f.exists()) return err(Response.Status.NOT_FOUND, "no file")
        val att = Hub.state.value.records.flatMap { it.files }.firstOrNull { File(base, it.path).canonicalFile == f }
        val mime = att?.mime ?: "application/octet-stream"
        val r = newFixedLengthResponse(Response.Status.OK, mime, FileInputStream(f), f.length())
        att?.let { r.addHeader("Content-Disposition", "inline; filename*=UTF-8''" + java.net.URLEncoder.encode(it.name, "UTF-8").replace("+", "%20")) }
        return r
    }

    private fun upload(s: IHTTPSession): Response {
        val recId = s.parameters["rec"]?.firstOrNull() ?: return err(Response.Status.BAD_REQUEST, "rec")
        val name = s.parameters["name"]?.firstOrNull() ?: L("Файл", "File")
        val mime = s.headers["content-type"]?.substringBefore(';') ?: "application/octet-stream"
        val data = bytes(s)
        val ext = name.substringAfterLast('.', "bin").take(8)
        val rel = "att/${UUID.randomUUID()}.$ext"
        val f = File(app.filesDir, rel)
        f.parentFile?.mkdirs()
        f.writeBytes(data)
        val cur = vm.get(recId) ?: return err(Response.Status.NOT_FOUND, "rec")
        vm.save(cur.copy(files = cur.files + Attachment(rel, name, mime, LocalDate.now().toString())))
        return ok("{\"ok\":true}")
    }

    private fun backup(): Response {
        val f = File(app.cacheDir, "pc-backup.zip")
        Hub.repo().writeBackup(Hub.state.value, f)
        val r = newFixedLengthResponse(Response.Status.OK, "application/zip", FileInputStream(f), f.length())
        r.addHeader("Content-Disposition", "attachment; filename=sobran-${LocalDate.now()}.zip")
        return r
    }
}
