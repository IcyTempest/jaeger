package com.dib.tracing;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.exporter.otlp.http.trace.OtlpHttpSpanExporter;
import io.opentelemetry.exporter.otlp.trace.OtlpGrpcSpanExporter;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;

import java.util.concurrent.TimeUnit;

class OtelConfig {

	private final OtelJaegerProperties properties;

	OtelConfig(OtelJaegerProperties properties) {
		this.properties = properties;
	}

	OpenTelemetry openTelemetry() {
		SpanExporter exporter = createExporter();

		SdkTracerProvider tracerProvider = SdkTracerProvider.builder()
				.setSampler(io.opentelemetry.sdk.trace.samplers.Sampler.alwaysOn())
				.addSpanProcessor(SimpleSpanProcessor.create(exporter))
				.setResource(io.opentelemetry.sdk.resources.Resource.builder()
						.put(AttributeKey.stringKey("service.name"), properties.getServiceName())
						.build())
				.build();

		return OpenTelemetrySdk.builder()
				.setTracerProvider(tracerProvider)
				.buildAndRegisterGlobal();
	}

	private SpanExporter createExporter() {
		String protocol = properties.getExporterProtocol();
		String endpoint = properties.getExporterEndpoint();
		int timeout = properties.getExporterTimeoutSeconds();

		if ("grpc".equalsIgnoreCase(protocol)) {
			return OtlpGrpcSpanExporter.builder()
					.setEndpoint(endpoint)
					.setTimeout(timeout, TimeUnit.SECONDS)
					.build();
		}

		return OtlpHttpSpanExporter.builder()
				.setEndpoint(endpoint)
				.setTimeout(timeout, TimeUnit.SECONDS)
				.build();
	}

	Tracer tracer(OpenTelemetry openTelemetry) {
		return openTelemetry.getTracer(properties.getServiceName());
	}
}
