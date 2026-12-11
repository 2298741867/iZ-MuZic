package com.izmuzic.app.ml

import com.izmuzic.app.telemetry.TelemetryManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioInferenceEngineTest {

    @Test
    fun scoreSession_healthySignals_returnsOptimal() {
        val result = AudioInferenceEngine.scoreSession(
            AudioFeatureVector(
                latencyMs = 40f,
                syncConfidence = 0.98f,
                proximityMeters = 10f,
                covenantSignals = 9
            )
        )

        assertEquals("OPTIMAL", result.status)
        assertTrue(result.healthScore >= 0.72f)
        assertEquals(1f, result.healthScore + result.anomalyProbability, 0.001f)
        assertEquals("litert-deterministic-tensor", result.runtime)
    }

    @Test
    fun scoreSession_midSignals_returnsDegraded() {
        val result = AudioInferenceEngine.scoreSession(
            AudioFeatureVector(
                latencyMs = 1200f,
                syncConfidence = 0.55f,
                proximityMeters = 250f,
                covenantSignals = 3
            )
        )

        assertEquals("DEGRADED", result.status)
        assertTrue(result.healthScore in 0.45f..0.72f)
    }

    @Test
    fun scoreSession_extremeOutOfRangeSignals_clampsAndReturnsAnomaly() {
        val result = AudioInferenceEngine.scoreSession(
            AudioFeatureVector(
                latencyMs = 9000f,
                syncConfidence = -1f,
                proximityMeters = 1000f,
                covenantSignals = 0
            )
        )

        assertEquals("ANOMALY", result.status)
        assertTrue(result.healthScore < 0.45f)
        assertTrue(result.anomalyProbability > 0.55f)
    }

    @Test
    fun telemetryManager_startsAndEndsSpansSafely() {
        TelemetryManager.init()
        val span = TelemetryManager.startSpan("test.audio.span", mapOf("env" to "jvm-unit"))
        span.end()
        TelemetryManager.recordAppStart("TestActivity")
    }
}
