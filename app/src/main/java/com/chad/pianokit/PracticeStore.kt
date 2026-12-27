package com.chad.pianokit

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
    private var log = readLog().apply { prune(LocalDate.now()) }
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

    fun history(): PracticeHistory {
        log.prune(LocalDate.now())
        return PracticeHistory(log.dayTotals(), log.lastSession)
    }

    fun restore(history: PracticeHistory, selection: ScaleSelection) {
        handler.removeCallbacks(save)
        dirty = false
        log = PracticeLog(history.days, history.last)
        prefs.edit()
            .putString("sessions", history().toJson().toString())
            .putInt("scale_root", selection.root)
            .putString("scale_type", selection.type.name)
            .apply()
        scale = selection
        refresh()
    }

    private fun saveLog() {
        if (!dirty) return
        dirty = false
        prefs.edit().putString("sessions", history().toJson().toString()).apply()
    }

    private fun readLog(): PracticeLog {
        val data = prefs.getString("sessions", null) ?: return PracticeLog()
        return try {
            val history = JSONObject(data).toHistory()
            PracticeLog(history.days, history.last)
        } catch (_: JSONException) {
            PracticeLog()
        } catch (_: DateTimeException) {
            PracticeLog()
        } catch (_: IllegalArgumentException) {
            PracticeLog()
        }
    }
}
