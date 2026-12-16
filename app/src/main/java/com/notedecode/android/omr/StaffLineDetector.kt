package com.notedecode.android.omr

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * First offline OMR stage: locate five-line musical staves in a rendered score page.
 *
 * This is structural analysis only. It deliberately does not invent notes or MusicXML.
 * The detector works on a down-scaled grayscale projection and requires no network,
 * model download, or native library.
 */
object StaffLineDetector {
    data class StaffSystem(
        val lineCenters: List<Int>,
        val averageSpacing: Float,
        val confidence: Float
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

    fun detect(source: Bitmap): Detection {
        require(source.width > 20 && source.height > 20) { "Image trop petite pour détecter une portée." }

        val scale = minOf(1f, MAX_WIDTH.toFloat() / source.width)
        val width = (source.width * scale).roundToInt().coerceAtLeast(1)
        val height = (source.height * scale).roundToInt().coerceAtLeast(1)
        val bitmap = if (width == source.width && height == source.height) {
            source
        } else {
            Bitmap.createScaledBitmap(source, width, height, true)
        }

        try {
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            val projection = IntArray(height)

            for (y in 0 until height) {
                var dark = 0
                val offset = y * width
                for (x in 0 until width) {
                    val color = pixels[offset + x]
                    val luminance = (77 * ((color shr 16) and 0xff) +
                        150 * ((color shr 8) and 0xff) +
                        29 * (color and 0xff)) shr 8
                    if (luminance < DARK_THRESHOLD) dark++
                }
                projection[y] = dark
            }

            val rowThreshold = (width * MIN_ROW_COVERAGE).roundToInt()
            val rawBands = mutableListOf<IntRange>()
            var start = -1
            for (y in 0 until height) {
                if (projection[y] >= rowThreshold) {
                    if (start < 0) start = y
                } else if (start >= 0) {
                    if (y - start <= MAX_LINE_THICKNESS) rawBands += start until y
                    start = -1
                }
            }
            if (start >= 0 && height - start <= MAX_LINE_THICKNESS) {
                rawBands += start until height
            }

            val centers = rawBands.map { band ->
                ((band.first + band.last) / 2f).roundToInt()
            }
            val systems = findFiveLineGroups(centers, projection, width, scale)
            return Detection(
                imageWidth = source.width,
                imageHeight = source.height,
                systems = systems,
                candidateLineCount = centers.size,
                message = if (systems.isEmpty()) {
                    "Aucune portée à cinq lignes détectée. Vérifie le cadrage et le contraste."
                } else {
                    "${systems.size} portée(s) détectée(s). La lecture des notes sera ajoutée à l'étape suivante."
                }
            )
        } finally {
            if (bitmap !== source) bitmap.recycle()
        }
    }

    private fun findFiveLineGroups(
        centers: List<Int>,
        projection: IntArray,
        width: Int,
        scale: Float
    ): List<StaffSystem> {
        if (centers.size < 5) return emptyList()
        val found = mutableListOf<StaffSystem>()
        var index = 0

        while (index <= centers.size - 5) {
            val group = centers.subList(index, index + 5)
            val gaps = (0 until 4).map { group[it + 1] - group[it] }
            val average = gaps.average().toFloat()
            val validSpacing = average >= MIN_SPACING && gaps.all {
                abs(it - average) <= maxOf(2f, average * SPACING_TOLERANCE)
            }

            if (validSpacing) {
                val lineCoverage = group.map { y ->
                    val safeY = y.coerceIn(0, projection.lastIndex)
                    projection[safeY].toFloat() / width
                }
                val coverageScore = (lineCoverage.average() / 0.85).coerceIn(0.0, 1.0).toFloat()
                val spread = (gaps.maxOrNull()!! - gaps.minOrNull()!!).toFloat()
                val spacingScore = (1f - spread / (average * 2f)).coerceIn(0f, 1f)
                found += StaffSystem(
                    lineCenters = group.map { (it / scale).roundToInt() },
                    averageSpacing = average / scale,
                    confidence = (coverageScore * 0.7f + spacingScore * 0.3f).coerceIn(0f, 1f)
                )
                index += 5
            } else {
                index++
            }
        }
        return found
    }

    private const val MAX_WIDTH = 1400
    private const val DARK_THRESHOLD = 150
    private const val MIN_ROW_COVERAGE = 0.28f
    private const val MAX_LINE_THICKNESS = 5
    private const val MIN_SPACING = 3f
    private const val SPACING_TOLERANCE = 0.35f
}
