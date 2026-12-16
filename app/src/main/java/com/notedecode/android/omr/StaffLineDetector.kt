package com.notedecode.android.omr

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Staff/system detector ported from the SATB model's documented preprocessing
 * strategy: longest horizontal runs, five-line grouping (allowing one intruder),
 * vertical-rule system grouping and per-staff crop growth.
 *
 * Coordinates returned to the caller are in the original bitmap coordinate space.
 */
object StaffLineDetector {
    data class StaffSystem(
        val lineCenters: List<Int>,
        val averageSpacing: Float,
        val confidence: Float,
        val cropLeft: Int = 0,
        val cropRight: Int = 0,
        val cropTop: Int = 0,
        val cropBottom: Int = 0,
        val systemIndex: Int = 0,
        val staffIndex: Int = 0,
        val voiceLabel: String = "Portée"
    ) {
        val top: Int get() = lineCenters.first()
        val bottom: Int get() = lineCenters.last()
    }

    data class Detection(
        val imageWidth: Int,
        val imageHeight: Int,
        val systems: List<StaffSystem>,
        val candidateLineCount: Int,
        val message: String
    )

    private data class StaffGeometry(
        val top: Int,
        val bottom: Int,
        val lineCenters: List<Float>,
        val spacing: Float
    )

    private data class CropBox(
        val left: Int, val top: Int, val right: Int, val bottom: Int,
        val padUp: Int, val padDown: Int
    )

    fun detect(source: Bitmap): Detection {
        require(source.width > 20 && source.height > 20) {
            "Image trop petite pour détecter une portée."
        }
        val scale = min(1f, MAX_DETECT_WIDTH.toFloat() / source.width)
        val width = (source.width * scale).roundToInt().coerceAtLeast(1)
        val height = (source.height * scale).roundToInt().coerceAtLeast(1)
        val bitmap = if (width == source.width && height == source.height) source
            else Bitmap.createScaledBitmap(source, width, height, true)

        try {
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            val ink = BooleanArray(pixels.size) { index ->
                val color = pixels[index]
                val luminance = (77 * ((color shr 16) and 0xff) +
                    150 * ((color shr 8) and 0xff) +
                    29 * (color and 0xff)) shr 8
                luminance < INK_LUMINANCE_THRESHOLD
            }

            val runs = findStaffLines(ink, width, height)
            val staves = groupLinesIntoStaves(runs)
            val groupedSystems = findSystems(ink, width, staves)
            val detected = mutableListOf<StaffSystem>()

            groupedSystems.forEachIndexed { systemIndex, staffIds ->
                if (staffIds.isEmpty()) return@forEachIndexed
                val systemTop = staves[staffIds.first()].top
                val systemBottom = staves[staffIds.last()].bottom
                var firstX = -1
                var lastX = -1
                for (x in 0 until width) {
                    var hasInk = false
                    for (y in systemTop..systemBottom) {
                        if (ink[y * width + x]) { hasInk = true; break }
                    }
                    if (hasInk) {
                        if (firstX < 0) firstX = x
                        lastX = x
                    }
                }
                val x0 = if (firstX >= 0) firstX else 0
                val x1 = if (lastX >= firstX) lastX + 1 else width

                staffIds.forEachIndexed { staffIndex, staffId ->
                    val staff = staves[staffId]
                    val previous = if (staffIndex > 0) staves[staffIds[staffIndex - 1]] else null
                    val next = if (staffIndex + 1 < staffIds.size) staves[staffIds[staffIndex + 1]] else null
                    val upLimit = previous?.let { (staff.top - it.bottom) / 2 }
                    val downLimit = next?.let { (next.top - staff.bottom) / 2 }
                    val padUp = growEdge(ink, width, height, x0, x1, staff.top, -1, staff.spacing, upLimit)
                    val padDown = growEdge(ink, width, height, x0, x1, staff.bottom, 1, staff.spacing, downLimit)
                    val cropTop = max(0, staff.top - padUp)
                    val cropBottom = min(height, staff.bottom + padDown + 1)
                    val centers = staff.lineCenters.map { (it / scale).roundToInt() }
                    val originalSpacing = staff.spacing / scale
                    val voice = if (staffIds.size == 4) SATB_LABELS[staffIndex]
                        else "Portée ${staffIndex + 1}"
                    detected += StaffSystem(
                        lineCenters = centers,
                        averageSpacing = originalSpacing,
                        confidence = staffConfidence(staff, width, ink),
                        cropLeft = (x0 / scale).roundToInt().coerceAtLeast(0),
                        cropRight = (x1 / scale).roundToInt().coerceAtMost(source.width),
                        cropTop = (cropTop / scale).roundToInt().coerceAtLeast(0),
                        cropBottom = (cropBottom / scale).roundToInt().coerceAtMost(source.height),
                        systemIndex = systemIndex,
                        staffIndex = staffIndex,
                        voiceLabel = voice
                    )
                }
            }

            val message = when {
                detected.isEmpty() ->
                    "Aucune portée fiable détectée. Essaie une image plus nette, droite et contrastée."
                else -> {
                    val systemCount = detected.map { it.systemIndex }.distinct().size
                    "$systemCount système(s), ${detected.size} portée(s) détectés. " +
                        "Ordre vertical utilisé pour les voix ; vérifie l'attribution avant lecture."
                }
            }
            return Detection(source.width, source.height, detected, runs.size, message)
        } finally {
            if (bitmap !== source) bitmap.recycle()
        }
    }

    private fun findStaffLines(ink: BooleanArray, width: Int, height: Int): List<IntRange> {
        val minRun = width * MIN_RUN_FRACTION
        val runs = mutableListOf<IntRange>()
        var start = -1
        for (y in 0 until height) {
            val row = y * width
            var longest = 0
            var current = 0
            var total = 0
            for (x in 0 until width) {
                if (ink[row + x]) {
                    current++
                    total++
                    if (current > longest) longest = current
                } else current = 0
            }
            val candidate = total >= minRun && longest >= minRun
            if (candidate && start < 0) start = y
            else if (!candidate && start >= 0) {
                runs += start until y
                start = -1
            }
        }
        if (start >= 0) runs += start until height
        return runs
    }

    private fun groupLinesIntoStaves(runs: List<IntRange>): List<StaffGeometry> {
        if (runs.size < 5) return emptyList()
        val tops = runs.map { it.first.toFloat() }
        val bottoms = runs.map { it.last.toFloat() }
        val centers = runs.map { (it.first + it.last) / 2f }
        val anchors = listOf(centers, tops, bottoms)
        val groups = mutableListOf<List<Int>>()
        var i = 0
        while (i + 4 < runs.size) {
            val straight = (i until i + 5).toList()
            if (fits(anchors, straight)) {
                groups += straight
                i += 5
                continue
            }
            var found: List<Int>? = null
            if (i + 5 < runs.size) {
                for (skip in 0..5) {
                    val candidate = (i until i + 6).filter { it != i + skip }
                    if (fits(anchors, candidate)) { found = candidate; break }
                }
            }
            if (found != null) {
                groups += found
                i = found.last() + 1
            } else i++
        }
        return groups.map { ids ->
            var bestSpread = Float.POSITIVE_INFINITY
            var bestMean = 0f
            for (anchor in anchors) {
                val gaps = (0 until 4).map { anchor[ids[it + 1]] - anchor[ids[it]] }
                val spread = (gaps.maxOrNull() ?: 0f) - (gaps.minOrNull() ?: 0f)
                if (spread < bestSpread) {
                    bestSpread = spread
                    bestMean = gaps.average().toFloat()
                }
            }
            StaffGeometry(
                top = runs[ids.first()].first,
                bottom = runs[ids.last()].last,
                lineCenters = ids.map { centers[it] },
                spacing = bestMean
            )
        }
    }

    private fun fits(anchors: List<List<Float>>, indices: List<Int>): Boolean =
        anchors.any { anchor ->
            val gaps = (0 until 4).map { anchor[indices[it + 1]] - anchor[indices[it]] }
            val mean = gaps.average().toFloat()
            mean > 0f && (gaps.maxOrNull()!! - gaps.minOrNull()!!) <= SPACING_TOLERANCE * mean
        }

    private fun findSystems(
        ink: BooleanArray,
        width: Int,
        staves: List<StaffGeometry>
    ): List<List<Int>> {
        if (staves.isEmpty()) return emptyList()
        val systems = mutableListOf(mutableListOf(0))
        for (i in 1 until staves.size) {
            val gapTop = staves[i - 1].bottom + 1
            val gapBottom = staves[i].top - 1
            var joined = false
            if (gapBottom > gapTop) {
                val rows = gapBottom - gapTop + 1
                for (x in 0 until width) {
                    var count = 0
                    for (y in gapTop..gapBottom) if (ink[y * width + x]) count++
                    if (count.toFloat() / rows >= MIN_CONNECTOR_COVERAGE) {
                        joined = true
                        break
                    }
                }
            }
            if (joined) systems.last() += i else systems += mutableListOf(i)
        }
        return systems
    }

    private fun growEdge(
        ink: BooleanArray,
        width: Int,
        height: Int,
        x0: Int,
        x1: Int,
        yStart: Int,
        direction: Int,
        spacing: Float,
        limit: Int?
    ): Int {
        val minPad = (MIN_PAD_SPACING * spacing).roundToInt()
        var maxPad = (MAX_PAD_SPACING * spacing).roundToInt()
        if (limit != null) maxPad = min(maxPad, limit)
        maxPad = max(maxPad, minPad)
        val gapNeed = max(1, (EMPTY_GAP_SPACING * spacing).roundToInt())
        var pad = minPad
        var emptyRun = 0
        var y = yStart + direction * minPad
        while (pad < maxPad) {
            y += direction
            if (y < 0 || y >= height) break
            var any = false
            for (x in x0 until x1) {
                if (ink[y * width + x]) { any = true; break }
            }
            emptyRun = if (any) 0 else emptyRun + 1
            if (emptyRun >= gapNeed) {
                pad -= emptyRun - 1
                break
            }
            pad++
        }
        return pad.coerceAtLeast(minPad)
    }

    private fun staffConfidence(staff: StaffGeometry, width: Int, ink: BooleanArray): Float {
        val coverage = staff.lineCenters.map { center ->
            val y = center.roundToInt().coerceIn(0, ink.size / width - 1)
            var count = 0
            for (x in 0 until width) if (ink[y * width + x]) count++
            count.toFloat() / width
        }.average().toFloat()
        return coverage.coerceIn(0f, 1f)
    }

    private const val MAX_DETECT_WIDTH = 1400
    private const val INK_LUMINANCE_THRESHOLD = 153
    private const val MIN_RUN_FRACTION = 0.10f
    private const val SPACING_TOLERANCE = 0.45f
    private const val MIN_CONNECTOR_COVERAGE = 0.80f
    private const val MIN_PAD_SPACING = 2f
    private const val MAX_PAD_SPACING = 3f
    private const val EMPTY_GAP_SPACING = 0.8f
    private val SATB_LABELS = listOf("Soprano", "Alto", "Ténor", "Basse")
}
