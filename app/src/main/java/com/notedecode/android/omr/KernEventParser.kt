package com.notedecode.android.omr

/** Converts the line model's Humdrum-kern token stream into readable note events. */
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
            val durationToken = record.firstOrNull { it.value in DURATIONS }
            val pitchToken = record.firstOrNull { PITCH.matches(it.value) }
            val rest = record.any { it.value == "r" }
            if (durationToken != null && (pitchToken != null || rest)) {
                val duration = DURATION_NAMES[durationToken.value.substringBefore('.')] ?: "durée inconnue"
                val pitch = pitchToken?.let { parsePitch(it.value, record) }
                val confidence = listOfNotNull(
                    durationToken.confidence,
                    pitchToken?.confidence
                ).average().toFloat()
                events += NoteEvent(
                    noteName = if (rest) "Silence" else pitch?.first ?: "Note inconnue",
                    octave = pitch?.second,
                    durationName = duration,
                    confidence = confidence,
                    isRest = rest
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
        if (!PITCH.matches(pitch)) return null
        val letter = pitch.first()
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
            else -> "?"
        }
        return (french + accidental) to octave
    }

    private val PITCH = Regex("^[A-Ga-g]+$")
    private val DURATIONS = setOf("0", "1", "2", "3", "4", "6", "8", "12", "16", "24", "32",
        "1.", "1..", "2.", "2..", "4.", "4..", "8.")
    private val DURATION_NAMES = mapOf(
        "0" to "longue", "1" to "ronde", "2" to "blanche", "3" to "noire pointée",
        "4" to "noire", "6" to "croche pointée", "8" to "croche",
        "12" to "double croche pointée", "16" to "double croche",
        "24" to "triple croche pointée", "32" to "triple croche"
    )
}
