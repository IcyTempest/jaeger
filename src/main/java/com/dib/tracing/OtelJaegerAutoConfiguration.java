package com.dib.tracing;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Tracer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

/**
 * Auto-configuration for OpenTelemetry + Jaeger tracing.
 * Activated when {@code @EnableOtelJaeger} is present.
 *
 * <p>When the OTel Java agent is attached at runtime (via RuntimeAttachRunListener),
 * it provides its own OpenTelemetry instance and automatically instruments HTTP clients.
 * In that case, the custom OpenTelemetry SDK, RestTemplate interceptor, and WebClientFilter
 * are skipped to avoid conflicts.</p>
 */
@Configuration
@ConditionalOnWebApplication
@ConditionalOnProperty(prefix = "oteljaeger", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(OtelJaegerProperties.class)
public class OtelJaegerAutoConfiguration {

	private static final Logger log = LoggerFactory.getLogger(OtelJaegerAutoConfiguration.class);

	@Bean
	@ConditionalOnMissingBean
	public OpenTelemetry openTelemetry(OtelJaegerProperties properties) {
		if (isAgentActive()) {
			log.info("OTel Java agent detected. Using agent-provided OpenTelemetry instance.");
			return io.opentelemetry.api.GlobalOpenTelemetry.get();
		}
		OtelConfig config = new OtelConfig(properties);
		return config.openTelemetry();
	}

	@Bean
	@ConditionalOnMissingBean
	public Tracer tracer(OpenTelemetry openTelemetry, OtelJaegerProperties properties) {
		return openTelemetry.getTracer(properties.getServiceName());
	}

	private static boolean isAgentActive() {
		if ("true".equals(System.getProperty(RuntimeAttachRunListener.AGENT_ACTIVE_PROPERTY))) {
			return true;
		}
		// Also detect the case where the agent was attached via -javaagent without
		// going through RuntimeAttachRunListener.
		try {
			Class.forName("io.opentelemetry.javaagent.OpenTelemetryAgent", false, null);
			return true;
		} catch (ClassNotFoundException e) {
			return false;
		}
	}
}
