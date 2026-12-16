package com.notedecode.android.omr

/** Rebuilds the model's separated Humdrum-kern subtokens into readable events. */
object KernEventParser {
    data class NoteEvent(
        val noteName: String,
        val octave: Int?,
        val durationName: String,
        val confidence: Float,
        val isRest: Boolean
    )

    fun parse(tokens: List<OnnxStaffRecognizer.Token>): List<NoteEvent> {
        val events = mutableListOf<NoteEvent>()
        var record = mutableListOf<OnnxStaffRecognizer.Token>()

        fun emit() {
            if (record.isEmpty()) return
            val durationToken = record.firstOrNull { DURATION.matches(it.value) }
            val pitchToken = record.firstOrNull { isPitch(it.value) }
            val isRest = record.any { it.value == "r" }

            // Clefs, key signatures, meters and barlines are structural records,
            // not note events. Keep this first display focused on sound events.
            if (durationToken != null && (pitchToken != null || isRest)) {
                val base = durationToken.value.takeWhile { it.isDigit() }
                val dots = durationToken.value.length - base.length
                val duration = durationName(base, dots)
                val pitch = pitchToken?.let { parsePitch(it.value, record) }
                val confidences = record.map { it.confidence }
                val confidence = confidences.minOrNull() ?: 0f
                events += NoteEvent(
                    noteName = if (isRest) "Silence" else pitch?.first ?: "Note inconnue",
                    octave = pitch?.second,
                    durationName = duration,
                    confidence = confidence,
                    isRest = isRest
                )
            }
            record = mutableListOf()
        }

        for (token in tokens) {
            if (token.value == "<b>") emit() else record += token
        }
        emit()
        return events
    }

    private fun parsePitch(
        pitch: String,
        record: List<OnnxStaffRecognizer.Token>
    ): Pair<String, Int>? {
        if (!isPitch(pitch)) return null
        val letter = pitch.first()
        // Humdrum kern octave convention: lowercase c is C4, uppercase C is C3.
        val octave = if (letter.isLowerCase()) 3 + pitch.length else 4 - pitch.length
        val accidental = when {
            record.any { it.value == "##" } -> " double dièse"
            record.any { it.value == "#" } -> " dièse"
            record.any { it.value == "--" } -> " double bémol"
            record.any { it.value == "-" } -> " bémol"
            record.any { it.value == "n" } -> " bécarre"
            else -> ""
        }
        val french = when (letter.uppercaseChar()) {
            'C' -> "Do"
            'D' -> "Ré"
            'E' -> "Mi"
            'F' -> "Fa"
            'G' -> "Sol"
            'A' -> "La"
            'B' -> "Si"
            else -> return null
        }
        return (french + accidental) to octave
    }

    private fun isPitch(value: String): Boolean {
        if (value.isEmpty()) return false
        val first = value.first()
        return first in "ABCDEFGabcdefg" && value.all { it == first }
    }

    private fun durationName(base: String, dots: Int): String {
        val name = DURATION_NAMES[base] ?: return "durée inconnue"
        return when (dots) {
            0 -> name
            1 -> "$name pointée"
            2 -> "$name doublement pointée"
            else -> "$name ($dots points)"
        }
    }

    private val DURATION = Regex("^(0|1|2|3|4|6|8|12|16|24|32)\\.*$")
    private val DURATION_NAMES = mapOf(
        "0" to "brève",
        "1" to "ronde",
        "2" to "blanche",
        "3" to "blanche pointée",
        "4" to "noire",
        "6" to "noire pointée",
        "8" to "croche",
        "12" to "croche pointée",
        "16" to "double croche",
        "24" to "double croche pointée",
        "32" to "triple croche"
    )
}
