package com.izmuzic.app.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolModelsTest {

    @Test
    fun operatorStateDefaults_arePositiveAndWellFormed() {
        val state = OperatorStateEntity()
        assertEquals(1, state.id)
        assertTrue(state.pointsBalance > 0)
        assertTrue(state.allocatedDataGb > state.dataUsedGb)
        assertEquals(1.0, state.activeYieldMultiplier, 0.0001)
    }

    @Test
    fun tunnelTelemetryDefaults_areConnectedAndHealthy() {
        val telemetry = TunnelTelemetry()
        assertTrue(telemetry.isConnected)
        assertTrue(telemetry.hasValidatedNetwork)
        assertTrue(telemetry.dnsZeroLeakVerified)
        assertTrue(telemetry.downloadSpeedMbps > telemetry.uploadSpeedMbps)
        assertTrue(telemetry.downlinkHistoryMbps.isNotEmpty())
        assertTrue(telemetry.uplinkHistoryMbps.isNotEmpty())
    }

    @Test
    fun enumLabels_areNonBlank() {
        RewardCategory.values().forEach { assertTrue(it.label.isNotBlank()) }
        CovenantStatus.values().forEach { assertTrue(it.label.isNotBlank()) }
        LedgerEventType.values().forEach { assertTrue(it.label.isNotBlank()) }
        TunnelHealthStatus.values().forEach { assertTrue(it.label.isNotBlank()) }
    }
}
