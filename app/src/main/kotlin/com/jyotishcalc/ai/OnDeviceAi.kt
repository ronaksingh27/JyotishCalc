package com.jyotishcalc.ai

import android.os.Build
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.SystemInstruction
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class AiAvailability { UNAVAILABLE, NEEDS_DOWNLOAD, AVAILABLE }

/**
 * Gemini Nano through ML Kit's Prompt API. The model lives in Android's AICore system service
 * (supported flagships only), so nothing is bundled in the APK and inference never leaves the phone.
 */
class OnDeviceAi {
    private var model: GenerativeModel? = null
    private fun client(): GenerativeModel = model ?: Generation.getClient().also { model = it }

    suspend fun availability(): AiAvailability {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return AiAvailability.UNAVAILABLE
        return try {
            when (client().checkStatus()) {
                FeatureStatus.AVAILABLE -> AiAvailability.AVAILABLE
                FeatureStatus.UNAVAILABLE -> AiAvailability.UNAVAILABLE
                else -> AiAvailability.NEEDS_DOWNLOAD          // downloadable or already downloading
            }
        } catch (e: Exception) {
            AiAvailability.UNAVAILABLE                          // no AICore / unsupported device
        }
    }

    /** Asks AICore to fetch the model (the system service downloads it, not this app). */
    fun download(): Flow<DownloadStatus> = client().download()

    /** Streams text deltas. */
    fun stream(system: String, user: String): Flow<String> =
        client().generateContentStream(
            generateContentRequest(SystemInstruction(system), TextPart(user)) {
                temperature = 0.3f
                maxOutputTokens = 400
            },
        ).map { it.candidates.firstOrNull()?.text.orEmpty() }

    fun close() {
        model?.close()
        model = null
    }
}
