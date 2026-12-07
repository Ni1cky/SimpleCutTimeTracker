package app.simplecut

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

data class Segment(val id: String, var start: Long, var end: Long?, var label: String?)

data class Label(val id: String, var name: String, var color: Int, var pinned: Boolean, val created: Long)

data class Settings(var stopWindowSec: Int = 3, var autoStopHours: Int = 24, var lockScreen: Boolean = true)

const val MINUTE = 60_000L
const val HOUR = 3_600_000L

val PALETTE = intArrayOf(
    0xFF2F6FED.toInt(), 0xFF12A150.toInt(), 0xFF8A4DFF.toInt(), 0xFFE8A10C.toInt(), 0xFFE0457B.toInt(),
    0xFF0EA5B7.toInt(), 0xFFA35F2C.toInt(), 0xFF5B6BD6.toInt(), 0xFF7A8A12.toInt(), 0xFFD0437A.toInt(),
    0xFF3D8B7D.toInt(), 0xFFB5651D.toInt()
)

/** Colours offered when the user picks one by hand: the automatic ones plus a few more. */
val PICKER_COLORS = intArrayOf(
    0xFF2F6FED.toInt(), 0xFF5B6BD6.toInt(), 0xFF0EA5B7.toInt(), 0xFF3D8B7D.toInt(), 0xFF12A150.toInt(), 0xFF7A8A12.toInt(),
    0xFFE8A10C.toInt(), 0xFFB5651D.toInt(), 0xFFA35F2C.toInt(), 0xFFE0457B.toInt(), 0xFFD0437A.toInt(), 0xFF8A4DFF.toInt(),
    0xFFD64545.toInt(), 0xFFF07B3F.toInt(), 0xFF2B9AF3.toInt(), 0xFF6D4C41.toInt(), 0xFF607D8B.toInt(), 0xFF37474F.toInt()
)

/** Result of a change the user asked for; message is shown when it could not be applied. */
sealed class Result {
    object Ok : Result()
    data class Error(val message: String) : Result()
}

/**
 * All data lives in one JSON file in the app's private folder. Everything goes through
 * this object, from the app screens, the widget and the notification alike.
 */
object Store {
    private lateinit var file: AtomicFile
    private var loaded = false

    val segments = mutableListOf<Segment>()
    val labels = mutableListOf<Label>()
    val settings = Settings()

    /** Bumped after every change; the screens observe it and redraw. */
    val version = MutableStateFlow(0)

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    /** Until this moment (wall clock, ms) a tap on Stop really stops. */
    @Volatile var armedUntil = 0L

    @Synchronized
    fun init(context: Context) {
        if (loaded) return
        file = AtomicFile(File(context.filesDir, "simplecut.json"))
        try {
            if (file.baseFile.exists()) parse(JSONObject(String(file.readFully(), Charsets.UTF_8)))
        } catch (e: Exception) {
            // A broken file is kept aside instead of being overwritten.
            try { file.baseFile.copyTo(File(context.filesDir, "simplecut-broken-${System.currentTimeMillis()}.json")) } catch (_: Exception) {}
        }
        loaded = true
    }

    private fun parse(o: JSONObject) {
        segments.clear(); labels.clear()
        val ls = o.optJSONArray("labels") ?: JSONArray()
        for (i in 0 until ls.length()) {
            val l = ls.getJSONObject(i)
            labels += Label(l.getString("i"), l.getString("n"), l.getInt("c"), l.optBoolean("p"), l.optLong("t"))
        }
        val ss = o.optJSONArray("segs") ?: JSONArray()
        for (i in 0 until ss.length()) {
            val s = ss.getJSONObject(i)
            segments += Segment(
                s.getString("i"), s.getLong("s"),
                if (s.isNull("e")) null else s.getLong("e"),
                if (s.isNull("l")) null else s.getString("l")
            )
        }
        segments.sortBy { it.start }
        o.optJSONObject("set")?.let {
            settings.stopWindowSec = it.optInt("win", 3)
            settings.autoStopHours = it.optInt("auto", 24)
            settings.lockScreen = it.optBoolean("lock", true)
        }
    }

    private fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("v", 1)
        o.put("labels", JSONArray().apply {
            labels.forEach { put(JSONObject().put("i", it.id).put("n", it.name).put("c", it.color).put("p", it.pinned).put("t", it.created)) }
        })
        o.put("segs", JSONArray().apply {
            segments.forEach {
                put(JSONObject().put("i", it.id).put("s", it.start).put("e", it.end ?: JSONObject.NULL).put("l", it.label ?: JSONObject.NULL))
            }
        })
        o.put("set", JSONObject().put("win", settings.stopWindowSec).put("auto", settings.autoStopHours).put("lock", settings.lockScreen))
        return o
    }

    @Synchronized
    private fun commit(context: Context) {
        segments.sortBy { it.start }
        val out = file.startWrite()
        try {
            out.write(toJson().toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
        }
        version.value = version.value + 1
        Surfaces.refresh(context)
    }

    // ---------- reading ----------

    fun now() = clock?.invoke() ?: System.currentTimeMillis()
    fun running(): Segment? = segments.lastOrNull { it.end == null }
    fun endOf(s: Segment) = s.end ?: now()
    fun label(id: String?): Label? = if (id == null) null else labels.firstOrNull { it.id == id }
    fun segment(id: String): Segment? = segments.firstOrNull { it.id == id }

    /** Segments that overlap [from, to), in time order. */
    fun inRange(from: Long, to: Long): List<Segment> = segments.filter { it.start < to && endOf(it) > from }

    fun previous(): Segment? = segments.lastOrNull { it.end != null }

    // ---------- the button ----------

    /** One press: closes the running segment at this moment and starts the next one here. */
    @Synchronized
    fun cut(context: Context): Long {
        autoStop(context, save = false)
        val t = now()
        running()?.let { it.end = maxOf(t, it.start) }
        segments += Segment(newId(), t, null, null)
        armedUntil = 0
        commit(context)
        Alarms.scheduleAutoStop(context)
        return t
    }

    /** Stop needs two presses within the window. Returns true when it stopped. */
    @Synchronized
    fun stopTap(context: Context): Boolean {
        val r = running() ?: return false
        val t = now()
        if (t < armedUntil) {
            r.end = t
            armedUntil = 0
            commit(context)
            Alarms.cancelAutoStop(context)
            return true
        }
        armedUntil = t + settings.stopWindowSec * 1000L
        version.value = version.value + 1
        Surfaces.refresh(context)
        val app = context.applicationContext
        mainHandler.postDelayed({ disarm(app) }, settings.stopWindowSec * 1000L + 100)
        return false
    }

    fun isArmed() = running() != null && now() < armedUntil

    @Synchronized
    fun disarm(context: Context) {
        if (armedUntil != 0L && now() >= armedUntil) {
            armedUntil = 0
            version.value = version.value + 1
            Surfaces.refresh(context)
        }
    }

    /** Closes a segment that has run past the limit exactly at the limit. */
    @Synchronized
    fun autoStop(context: Context, save: Boolean = true): Boolean {
        val r = running() ?: return false
        val limit = settings.autoStopHours * HOUR
        if (now() - r.start >= limit) {
            r.end = r.start + limit
            if (save) commit(context)
            return true
        }
        return false
    }

    // ---------- labels ----------

    @Synchronized
    fun assign(context: Context, segId: String, labelId: String?) {
        segment(segId)?.label = labelId
        commit(context)
    }

    @Synchronized
    fun createLabel(context: Context, name: String, pinned: Boolean): Label {
        val trimmed = name.trim()
        labels.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }?.let { return it }
        val used = labels.map { it.color }.toSet()
        val color = PALETTE.firstOrNull { it !in used } ?: PALETTE[labels.size % PALETTE.size]
        val l = Label(newId(), trimmed, color, pinned, now())
        labels += l
        commit(context)
        return l
    }

    @Synchronized
    fun setPinned(context: Context, id: String, pinned: Boolean) {
        label(id)?.pinned = pinned
        commit(context)
    }

    @Synchronized
    fun setColor(context: Context, id: String, color: Int) {
        label(id)?.color = color
        commit(context)
    }

    @Synchronized
    fun rename(context: Context, id: String, name: String) {
        val t = name.trim()
        if (t.isEmpty()) return
        label(id)?.name = t
        commit(context)
    }

    // ---------- editing ----------

    @Synchronized
    fun delete(context: Context, id: String): Segment? {
        val s = segment(id) ?: return null
        segments.remove(s)
        commit(context)
        Alarms.scheduleAutoStop(context)
        return s
    }

    @Synchronized
    fun restore(context: Context, s: Segment) {
        val r = running()
        if (s.end == null && r != null) s.end = maxOf(s.start, r.start)
        segments += s
        commit(context)
        Alarms.scheduleAutoStop(context)
    }

    /**
     * New start and end for a segment. With [moveNeighbours] the touching segments move their
     * shared boundary too, so no gap or overlap appears.
     */
    @Synchronized
    fun editTime(context: Context, id: String, pickedStart: Long, pickedEnd: Long?, moveNeighbours: Boolean): Result {
        val s = segment(id) ?: return Result.Error("Отрезок не найден")
        val prevAdj = segments.firstOrNull { it.id != s.id && it.end == s.start }
        val nextAdj = if (s.end != null) segments.firstOrNull { it.id != s.id && it.start == s.end } else null
        // Times are picked to the minute, boundaries are kept to the millisecond. A time picked in the
        // same minute as a neighbour's boundary docks exactly onto it instead of overlapping by seconds.
        val fixed = segments.filter { it.id != s.id && !(moveNeighbours && (it === prevAdj || it === nextAdj)) }
        val newStart = fixed.mapNotNull { it.end }.firstOrNull { minuteOf(it) == minuteOf(pickedStart) && it < pickedStart + MINUTE } ?: pickedStart
        val newEnd = pickedEnd?.let { pe -> fixed.map { it.start }.firstOrNull { minuteOf(it) == minuteOf(pe) } ?: pe }
        if (newEnd != null && newEnd <= newStart) return Result.Error("Конец должен быть позже начала")
        if (newStart > now()) return Result.Error("Начало не может быть в будущем")
        if (newEnd != null && newEnd > now()) return Result.Error("Конец не может быть в будущем")
        val prev = prevAdj
        val next = nextAdj
        if (moveNeighbours) {
            if (prev != null && newStart <= prev.start) return Result.Error("Начало заходит за весь предыдущий отрезок. Удали его или поставь время позже.")
            if (next != null && newEnd != null && endOf(next) <= newEnd) return Result.Error("Конец заходит за весь следующий отрезок.")
        }
        val others = segments.filter { it.id != s.id && !(moveNeighbours && (it === prev || it === next)) }
        val e = newEnd ?: now()
        if (others.any { it.start < e && endOf(it) > newStart }) return Result.Error("Пересекается с другим отрезком. Включи «Двигать соседние» или поправь время.")
        if (moveNeighbours) {
            prev?.end = newStart
            if (next != null && newEnd != null) next.start = newEnd
        }
        s.start = newStart
        if (s.end != null) s.end = newEnd
        commit(context)
        Alarms.scheduleAutoStop(context)
        return Result.Ok
    }

    private fun minuteOf(t: Long) = Math.floorDiv(t, MINUTE)

    /** Cuts a segment in two at [at]; the second part has no label. Returns its id. */
    @Synchronized
    fun split(context: Context, id: String, at: Long): String? {
        val s = segment(id) ?: return null
        if (at <= s.start || at >= endOf(s)) return null
        val n = Segment(newId(), at, s.end, null)
        s.end = at
        segments += n
        commit(context)
        Alarms.scheduleAutoStop(context)
        return n.id
    }

    @Synchronized
    fun updateSettings(context: Context, block: Settings.() -> Unit) {
        settings.block()
        commit(context)
        autoStop(context)
        Alarms.scheduleAutoStop(context)
    }

    // ---------- export ----------

    fun csv(): String {
        val zone = ZoneId.systemDefault()
        val f = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        val sb = StringBuilder("start,end,duration_min,label\n")
        for (s in segments) {
            val st = f.format(Instant.ofEpochMilli(s.start).atZone(zone))
            val en = s.end?.let { f.format(Instant.ofEpochMilli(it).atZone(zone)) } ?: ""
            val name = label(s.label)?.name?.let { "\"" + it.replace("\"", "\"\"") + "\"" } ?: ""
            sb.append(st).append(',').append(en).append(',').append((endOf(s) - s.start) / MINUTE).append(',').append(name).append('\n')
        }
        return sb.toString()
    }

    private fun newId() = UUID.randomUUID().toString().substring(0, 12)

    /** Tests only: forget everything and start from an empty file. */
    @Synchronized
    fun resetForTests(context: Context) {
        File(context.filesDir, "simplecut.json").delete()
        segments.clear(); labels.clear()
        settings.stopWindowSec = 3; settings.autoStopHours = 24; settings.lockScreen = true
        armedUntil = 0
        loaded = false
        init(context)
    }

    /** Tests only: read the file again, as after the app was restarted. */
    @Synchronized
    fun reloadForTests(context: Context) {
        segments.clear(); labels.clear()
        loaded = false
        init(context)
    }

    /** Tests only: a fixed clock. */
    @Volatile var clock: (() -> Long)? = null
}

// ---------- time helpers ----------

object Days {
    val zone: ZoneId get() = ZoneId.systemDefault()
    fun dateOf(t: Long): LocalDate = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
    fun startOf(d: LocalDate): Long = d.atStartOfDay(zone).toInstant().toEpochMilli()
    fun today(): LocalDate = dateOf(Store.now())
    fun weekStart(d: LocalDate): LocalDate = d.minusDays((d.dayOfWeek.value - 1).toLong())
}
