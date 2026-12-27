package com.chad.pianokit

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.time.Instant
import java.time.LocalDate

internal data class PracticeHistory(val days: Map<LocalDate, PracticeDay>, val last: PracticeSession?)

internal data class ReadingHistory(
    val level: ReadingLevel,
    val best: Map<ReadingLevel, ReadingBest>,
    val misses: Map<Int, Int>,
)

internal data class PracticeBackup(
    val history: PracticeHistory,
    val scale: ScaleSelection,
    val reading: ReadingHistory,
    val midiOutVolume: Int? = null,
    val options: PianoPreferences? = null,
) {
    fun encode(): String {
        val best = JSONObject()
        reading.best.forEach { (level, score) ->
            best.put(level.name, JSONArray().put(score.attempts).put(score.correct).put(score.streak))
        }
        val misses = JSONObject()
        reading.misses.forEach { (pitch, count) -> misses.put(pitch.toString(), count) }
        return JSONObject()
            .put("format", "chads-piano-kit")
            .put("version", 1)
            .put("practice", history.toJson())
            .put("scale", JSONObject().put("root", scale.root).put("type", scale.type.name))
            .put("reading", JSONObject().put("level", reading.level.name).put("best", best).put("misses", misses))
            .put("midiOutVolume", midiOutVolume)
            .put("options", options?.let {
                JSONObject().put("tabletVolume", it.tabletVolume).put("rollNames", it.rollNames)
                    .put("spelling", it.spelling.name).put("goalMinutes", it.goalMinutes)
                    .put("midiInput", it.midiInput).put("midiOutput", it.midiOutput)
            })
            .toString()
    }

    companion object {
        const val MAX_BYTES = 1_048_576

        fun decode(text: String): PracticeBackup {
            val document = JSONTokener(text)
            val json = document.nextValue() as? JSONObject ?: throw IllegalArgumentException("Expected a backup object")
            require(document.nextClean() == '\u0000')
            require(json.getString("format") == "chads-piano-kit" && json.get("version").integer(1..1) == 1)
            val scale = json.getJSONObject("scale")
            val reading = json.getJSONObject("reading")
            val best = reading.getJSONObject("best")
            val misses = reading.getJSONObject("misses")
            return PracticeBackup(
                json.getJSONObject("practice").toHistory(),
                ScaleSelection(scale.get("root").integer(chromaticNames.indices), ScaleType.valueOf(scale.getString("type"))),
                ReadingHistory(
                    ReadingLevel.valueOf(reading.getString("level")),
                    best.keys().asSequence().associate { key ->
                        val score = best.getJSONArray(key)
                        require(score.length() == 3)
                        val attempts = score.get(0).integer(0 until Int.MAX_VALUE)
                        val correct = score.get(1).integer(0..attempts)
                        ReadingLevel.valueOf(key) to ReadingBest(attempts, correct, score.get(2).integer(0..correct))
                    },
                    misses.keys().asSequence().associate { key ->
                        val pitch = key.toInt()
                        require(pitch in 0..127 && key == pitch.toString())
                        pitch to misses.get(key).integer(1..12)
                    },
                ),
                if (json.has("midiOutVolume")) json.get("midiOutVolume").integer(MIDI_OUT_VOLUME_RANGE) else null,
                if (json.has("options")) json.getJSONObject("options").let {
                    val goal = it.get("goalMinutes").integer(0..120)
                    require(goal == 0 || goal >= 5)
                    PianoPreferences(
                        it.get("tabletVolume").integer(0..100), it.get("rollNames") as? Boolean
                            ?: throw IllegalArgumentException("Expected a boolean"),
                        NoteSpelling.valueOf(it.getString("spelling")), goal,
                        if (it.has("midiInput")) it.getString("midiInput") else null,
                        if (it.has("midiOutput")) it.getString("midiOutput") else null,
                    )
                } else null,
            )
        }
    }
}

internal fun PracticeHistory.toJson(): JSONObject {
    val encodedDays = JSONObject()
    days.forEach { (date, day) -> encodedDays.put(date.toString(), JSONArray().put(day.millis).put(day.notes)) }
    return JSONObject().put("days", encodedDays).also { json ->
        last?.let { json.put("last", JSONArray().put(it.startedAt.toEpochMilli()).put(it.millis)) }
    }
}

internal fun JSONObject.toHistory(): PracticeHistory {
    val days = getJSONObject("days")
    return PracticeHistory(
        days.keys().asSequence().associate { key ->
            val date = LocalDate.parse(key)
            val day = days.getJSONArray(key)
            require(date.year in 1..9999 && day.length() == 2)
            date to PracticeDay(day.get(0).whole(0L..172_800_000L), day.get(1).integer(0 until Int.MAX_VALUE))
        },
        if (has("last")) getJSONArray("last").let { last ->
            require(last.length() == 2)
            PracticeSession(
                Instant.ofEpochMilli(last.get(0).whole(-62_135_596_800_000L..253_402_300_799_999L)),
                last.get(1).whole(0L..Long.MAX_VALUE),
            )
        } else null,
    )
}

private fun Any.integer(range: IntRange): Int = whole(range.first.toLong()..range.last.toLong()).toInt()

private fun Any.whole(range: LongRange): Long {
    val value = when (this) {
        is Int -> toLong()
        is Long -> this
        else -> throw IllegalArgumentException("Expected an integer")
    }
    require(value in range)
    return value
}
