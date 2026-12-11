package com.izmuzic.app.telemetry

import io.opentelemetry.api.GlobalOpenTelemetry
import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.api.common.Attributes
import io.opentelemetry.api.trace.Span
import io.opentelemetry.api.trace.Tracer
import io.opentelemetry.sdk.OpenTelemetrySdk
import io.opentelemetry.sdk.trace.SdkTracerProvider
import java.util.concurrent.atomic.AtomicBoolean

object TelemetryManager {
    private const val SERVICE_NAME = "iz-muzic-android"
    private val initialized = AtomicBoolean(false)

    private val tracer: Tracer by lazy {
        init()
        GlobalOpenTelemetry.getTracer(SERVICE_NAME, "1.0.0")
    }

    fun init() {
        if (!initialized.compareAndSet(false, true)) return
        val tracerProvider = SdkTracerProvider.builder().build()
        val sdk = OpenTelemetrySdk.builder()
            .setTracerProvider(tracerProvider)
            .build()
        runCatching { GlobalOpenTelemetry.set(sdk) }
    }

    fun startSpan(name: String, attributes: Map<String, String> = emptyMap()): Span {
        val builder = tracer.spanBuilder(name)
        attributes.forEach { (k, v) -> builder.setAttribute(k, v) }
        return builder.startSpan()
    }

    fun recordAppStart(activityName: String) {
        val span = startSpan(
            "android.app.start",
            mapOf("android.activity" to activityName, "service.name" to SERVICE_NAME)
        )
        span.addEvent(
            "activity.onCreate",
            Attributes.of(AttributeKey.stringKey("activity"), activityName)
        )
        span.end()
    }
}
