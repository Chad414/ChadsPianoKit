package com.chad.pianokit

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal data class ScaleSelection(val root: Int = 0, val type: ScaleType = ScaleType.Major)

internal class PracticeStore(context: Context) {
    private val prefs = context.getSharedPreferences("practice", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    private val log = readLog()
    private var dirty = false
    private val save = Runnable { saveLog() }

    var summary by mutableStateOf(log.summary(LocalDate.now()))
        private set
    var scale by mutableStateOf(
        ScaleSelection(
            prefs.getInt("scale_root", 0).coerceIn(chromaticNames.indices),
            ScaleType.entries.find { it.name == prefs.getString("scale_type", null) } ?: ScaleType.Major,
        ),
    )
        private set

    fun selectScale(selection: ScaleSelection) {
        scale = selection
        prefs.edit().putInt("scale_root", selection.root).putString("scale_type", selection.type.name).apply()
    }

    fun record(pressed: Boolean) {
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        val recorded = log.record(now, pressed, zone)
        summary = log.summary(now.atZone(zone).toLocalDate())
        if (recorded && !dirty) {
            dirty = true
            handler.postDelayed(save, 2_000)
        }
    }

    fun refresh() {
        summary = log.summary(LocalDate.now())
    }

    fun endSession() {
        log.endSession()
        handler.removeCallbacks(save)
        saveLog()
    }

    private fun saveLog() {
        if (!dirty) return
        dirty = false
        val days = JSONObject()
        log.dayTotals().forEach { (date, day) ->
            days.put(date.toString(), JSONArray().put(day.millis).put(day.notes))
        }
        val data = JSONObject().put("days", days)
        log.lastSession?.let { data.put("last", JSONArray().put(it.startedAt.toEpochMilli()).put(it.millis)) }
        prefs.edit().putString("sessions", data.toString()).apply()
    }

    private fun readLog(): PracticeLog {
        val data = prefs.getString("sessions", null) ?: return PracticeLog()
        return try {
            val json = JSONObject(data)
            val days = json.getJSONObject("days")
            PracticeLog(
                days.keys().asSequence().associate { key ->
                    val values = days.getJSONArray(key)
                    LocalDate.parse(key) to PracticeDay(values.getLong(0), values.getInt(1))
                },
                json.optJSONArray("last")?.let { PracticeSession(Instant.ofEpochMilli(it.getLong(0)), it.getLong(1)) },
            )
        } catch (_: JSONException) {
            PracticeLog()
        } catch (_: DateTimeException) {
            PracticeLog()
        }
    }
}
