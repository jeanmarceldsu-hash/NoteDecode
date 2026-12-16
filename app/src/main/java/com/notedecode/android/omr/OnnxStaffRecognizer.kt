package com.notedecode.android.omr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.json.JSONObject
import java.nio.FloatBuffer
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Offline CRNN+CTC recognizer for one cropped staff at a time.
 * Input: float32 [1,1,128,width], ink near 1 and paper near 0.
 */
object OnnxStaffRecognizer {
    data class Token(val value: String, val confidence: Float)
    data class Result(val tokens: List<Token>, val elapsedMillis: Long) {
        val text: String get() = tokens.joinToString(" ") { it.value }
    }

    private val lock = Any()
    @Volatile private var cachedSession: OrtSession? = null
    @Volatile private var cachedVocabulary: List<String>? = null

    fun recognize(context: Context, page: Bitmap, staff: StaffLineDetector.StaffSystem): Result {
        val started = System.nanoTime()
        val modelSession = session(context.applicationContext)
        val vocab = vocabulary(context.applicationContext)
        val input = prepareInput(page, staff)
        val tensor = OnnxTensor.createTensor(
            OrtEnvironment.getEnvironment(),
            FloatBuffer.wrap(input.values),
            longArrayOf(1, 1, MODEL_HEIGHT.toLong(), input.width.toLong())
        )
        val output = try {
            modelSession.run(mapOf("input" to tensor)).use { result ->
                @Suppress("UNCHECKED_CAST")
                val logits = result.get("logits").get().value as Array<Array<FloatArray>>
                decode(logits[0], vocab)
            }
        } finally {
            tensor.close()
            input.bitmap.recycle()
        }
        return Result(output, (System.nanoTime() - started) / 1_000_000)
    }

    private data class PreparedInput(
        val bitmap: Bitmap,
        val values: FloatArray,
        val width: Int
    )

    private fun prepareInput(page: Bitmap, staff: StaffLineDetector.StaffSystem): PreparedInput {
        val cropLeft = staff.cropLeft.coerceIn(0, page.width - 1)
        val cropRight = staff.cropRight.coerceIn(cropLeft + 1, page.width)
        val cropTop = staff.cropTop.coerceIn(0, page.height - 1)
        val cropBottom = staff.cropBottom.coerceIn(cropTop + 1, page.height)
        require(cropRight > cropLeft && cropBottom > cropTop) {
            "La portée détectée ne peut pas être recadrée."
        }

        val scale = TARGET_SPACING / staff.averageSpacing.coerceAtLeast(1f)
        val scaledWidth = ceil((cropRight - cropLeft) * scale).toInt().coerceAtLeast(1)
        val scaledHeight = (cropBottom - cropTop) * scale
        val width = minOf(MAX_MODEL_WIDTH, scaledWidth)
        val normalized = Bitmap.createBitmap(width, MODEL_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(normalized)
        canvas.drawColor(Color.WHITE)
        val staffTopInCrop = staff.top - cropTop
        val destTop = ((MODEL_HEIGHT - 4f * TARGET_SPACING) / 2f -
            staffTopInCrop * scale).roundToInt()
        val destBottom = destTop + scaledHeight.roundToInt()
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(
            page,
            Rect(cropLeft, cropTop, cropRight, cropBottom),
            RectF(0f, destTop.toFloat(), scaledWidth.toFloat(), destBottom.toFloat()),
            paint
        )

        val pixels = IntArray(width * MODEL_HEIGHT)
        normalized.getPixels(pixels, 0, width, 0, 0, width, MODEL_HEIGHT)
        val values = FloatArray(pixels.size)
        for (i in pixels.indices) {
            val color = pixels[i]
            val luminance = (77 * Color.red(color) + 150 * Color.green(color) +
                29 * Color.blue(color)) shr 8
            values[i] = (255 - luminance) / 255f
        }
        return PreparedInput(normalized, values, width)
    }

    private fun decode(logits: Array<FloatArray>, vocab: List<String>): List<Token> {
        val decoded = mutableListOf<Token>()
        var previous = -1
        var currentDecodedIndex = -1
        var confidenceSum = 0.0
        var confidenceCount = 0

        for (frame in logits) {
            if (frame.isEmpty()) continue
            var bestIndex = 0
            var bestValue = frame[0]
            for (i in 1 until frame.size) {
                if (frame[i] > bestValue) {
                    bestValue = frame[i]
                    bestIndex = i
                }
            }

            if (bestIndex == 0) {
                currentDecodedIndex = -1
                confidenceSum = 0.0
                confidenceCount = 0
            } else {
                var expSum = 0.0
                for (value in frame) expSum += exp((value - bestValue).toDouble())
                val confidence = (1.0 / expSum).toFloat().coerceIn(0f, 1f)

                if (bestIndex != previous) {
                    val tokenIndex = bestIndex - 1
                    currentDecodedIndex = if (tokenIndex in vocab.indices) {
                        decoded.add(Token(vocab[tokenIndex], confidence))
                        decoded.lastIndex
                    } else -1
                    confidenceSum = confidence.toDouble()
                    confidenceCount = 1
                } else if (currentDecodedIndex >= 0) {
                    confidenceSum += confidence
                    confidenceCount++
                    decoded[currentDecodedIndex] = decoded[currentDecodedIndex].copy(
                        confidence = (confidenceSum / confidenceCount).toFloat()
                    )
                }
            }
            previous = bestIndex
        }
        return decoded
    }

    private fun session(context: Context): OrtSession {
        cachedSession?.let { return it }
        synchronized(lock) {
            cachedSession?.let { return it }
            val modelBytes = context.assets.open(MODEL_ASSET).use { it.readBytes() }
            val options = OrtSession.SessionOptions()
            try {
                options.setIntraOpNumThreads(2)
                val created = OrtEnvironment.getEnvironment().createSession(modelBytes, options)
                cachedSession = created
                return created
            } finally {
                options.close()
            }
        }
    }

    private fun vocabulary(context: Context): List<String> {
        cachedVocabulary?.let { return it }
        synchronized(lock) {
            cachedVocabulary?.let { return it }
            val json = context.assets.open(VOCAB_ASSET).bufferedReader().use { it.readText() }
            val array = JSONObject(json).getJSONArray("tokens")
            val tokens = List(array.length()) { index -> array.getString(index) }
            cachedVocabulary = tokens
            return tokens
        }
    }

    private const val MODEL_ASSET = "omr/omr-line.fp32.onnx"
    private const val VOCAB_ASSET = "omr/vocab.json"
    private const val MODEL_HEIGHT = 128
    private const val TARGET_SPACING = 10f
    private const val MAX_MODEL_WIDTH = 1400
}
