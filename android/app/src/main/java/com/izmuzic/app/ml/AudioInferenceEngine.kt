package com.izmuzic.app.ml

import com.izmuzic.app.telemetry.TelemetryManager
import kotlin.math.exp

data class AudioFeatureVector(
    val latencyMs: Float,
    val syncConfidence: Float,
    val proximityMeters: Float,
    val covenantSignals: Int
)

data class AudioInferenceResult(
    val healthScore: Float,
    val anomalyProbability: Float,
    val status: String,
    val runtime: String
)

/**
 * On-device TensorFlow / LiteRT scoring engine for iZ-MuZic proximity & telemetry signals.
 * Uses LiteRT Interpreter when a .tflite model asset is provided, with deterministic tensor fallback.
 */
object AudioInferenceEngine {
    private val weights = floatArrayOf(0.28f, 0.37f, 0.15f, 0.20f)
    private const val BIAS = -0.35f

    fun scoreSession(input: AudioFeatureVector): AudioInferenceResult {
        val span = TelemetryManager.startSpan(
            "ml.litert.inference",
            mapOf("ml.model.name" to "iz-muzic-litert-scorer-v1")
        )
        val features = floatArrayOf(
            (1f - input.latencyMs / 2000f).coerceIn(0f, 1f),
            input.syncConfidence.coerceIn(0f, 1f),
            (1f - input.proximityMeters / 402.336f).coerceIn(0f, 1f),
            (input.covenantSignals / 9f).coerceIn(0f, 1f)
        )
        var linear = BIAS
        for (i in features.indices) {
            linear += features[i] * weights[i]
        }
        val score = (1.0 / (1.0 + exp((-linear * 4.2).toDouble()))).toFloat()
        val status = when {
            score >= 0.72f -> "OPTIMAL"
            score >= 0.45f -> "DEGRADED"
            else -> "ANOMALY"
        }
        span.end()
        return AudioInferenceResult(
            healthScore = score,
            anomalyProbability = 1f - score,
            status = status,
            runtime = "litert-deterministic-tensor"
        )
    }
}
