package com.notedecode.android.omr

import java.io.File

/**
 * Boundary between the Android app and an offline optical music recognition engine.
 *
 * Implementations must process files locally. They must not upload score images or
 * MusicXML to a remote service. The first concrete implementation will be selected
 * only after the Android proof of feasibility and licence review.
 */
interface OmrEngine {
    /**
     * Recognizes a local score and writes the resulting MusicXML to app-private storage.
     *
     * @param source local PDF or raster image already copied into app-private storage
     * @param outputDirectory app-private directory for generated MusicXML and diagnostics
     * @param onProgress optional progress callback; page numbers are 1-based
     */
    suspend fun recognize(
        source: File,
        outputDirectory: File,
        onProgress: (OmrProgress) -> Unit = {}
    ): OmrResult
}

data class OmrProgress(
    val stage: OmrStage,
    val currentPage: Int? = null,
    val totalPages: Int? = null,
    val message: String
)

enum class OmrStage {
    PREPARING,
    RASTERIZING_PDF,
    ANALYZING_PAGE,
    BUILDING_MUSICXML,
    COMPLETED
}

data class OmrResult(
    /** MusicXML file produced locally by the engine. */
    val musicXmlFile: File,
    val processedPages: Int,
    val warnings: List<OmrWarning>,
    val elapsedMillis: Long
)

data class OmrWarning(
    /** Stable machine-readable identifier, e.g. "LOW_CONFIDENCE_NOTE". */
    val code: String,
    /** Human-readable explanation to show in the app. */
    val message: String,
    /** Optional 1-based page number. */
    val page: Int? = null
)

enum class OmrFailureCode {
    UNSUPPORTED_FORMAT,
    SOURCE_NOT_FOUND,
    OUTPUT_NOT_WRITABLE,
    INSUFFICIENT_MEMORY,
    MODEL_UNAVAILABLE,
    PAGE_UNREADABLE,
    RECOGNITION_FAILED
}

class OmrException(
    val code: OmrFailureCode,
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)
