package com.dib.tracing;

import io.opentelemetry.contrib.attach.RuntimeAttach;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ConfigurableBootstrapContext;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringApplicationRunListener;

/**
 * SpringApplicationRunListener that programmatically attaches the OpenTelemetry Java agent
 * at application startup.
 *
 * <p>When the agent attaches successfully, it provides its own OpenTelemetry SDK and
 * automatically instruments HTTP clients (RestTemplate, WebClient/Reactor Netty).</p>
 *
 * <p>Default agent configuration disables server-side instrumentations (Tomcat, Spring MVC)
 * to avoid deadlocks on macOS Apple Silicon + Netty 4.1.70. Only HTTP client instrumentations
 * (HttpURLConnection for RestTemplate, Reactor Netty for WebClient) are enabled.</p>
 *
 * <p>Users can override any setting via system properties ({@code -Dotel.*}) or
 * environment variables ({@code OTEL_*}).</p>
 *
 * <p>Limitations:
 * <ul>
 *   <li>Requires JDK (not JRE)</li>
 *   <li>Requires {@code -XX:+EnableDynamicAgentLoading} on Java 21+</li>
 *   <li>The agent cannot be updated independently of the application</li>
 * </ul>
 */
public class RuntimeAttachRunListener implements SpringApplicationRunListener {

    private static final Logger log = LoggerFactory.getLogger(RuntimeAttachRunListener.class);

    public static final String AGENT_ACTIVE_PROPERTY = "oteljaeger.agent.active";
    private static final String AGENT_CLASS_NAME = "io.opentelemetry.javaagent.OpenTelemetryAgent";

    public RuntimeAttachRunListener(SpringApplication application, String[] args) {
    }

    @Override
    public void starting(ConfigurableBootstrapContext bootstrapContext) {
        try {
            log.info("RuntimeAttachRunListener starting.");
            setDefaultAgentConfig();

            if (isAgentAlreadyAttached()) {
                log.info("OpenTelemetry Java agent is already attached.");
                System.setProperty(AGENT_ACTIVE_PROPERTY, "true");
                return;
            }

            if (RuntimeAttach.class.getResource("/otel-agent.jar") == null) {
                log.warn("Embedded OpenTelemetry agent JAR (/otel-agent.jar) is not available on the classpath. "
                        + "Runtime attach will likely fail.");
            }

            log.info("Attempting runtime attach of OpenTelemetry Java agent...");
            RuntimeAttach.attachJavaagentToCurrentJvm();

            if (isAgentAlreadyAttached()) {
                System.setProperty(AGENT_ACTIVE_PROPERTY, "true");
                log.info("OpenTelemetry Java agent attached successfully. "
                        + "Agent-provided instrumentation will handle HTTP client tracing.");
            } else {
                // RuntimeAttach returned without throwing, but the agent class is not present.
                // This usually means one of its internal guards (main-method check, disabled flag,
                // already attached) prevented the attachment.
                System.setProperty(AGENT_ACTIVE_PROPERTY, "false");
                log.warn("Runtime attach of OpenTelemetry Java agent did not report an error, "
                        + "but the agent is not loaded.");
            }
        } catch (Exception e) {
            System.setProperty(AGENT_ACTIVE_PROPERTY, "false");
            log.warn("Failed to attach OpenTelemetry Java agent at runtime. "
                    + "Library-created WebClient tracing may not work. "
                    + "Consider using -javaagent JVM argument instead. Error: {}", e.getMessage(), e);
        }
    }

    /**
     * Returns {@code true} if the OTel Javaagent has already been loaded into this JVM
     * (for example via -javaagent or a previous runtime attach).
     */
    private boolean isAgentAlreadyAttached() {
        try {
            Class.forName(AGENT_CLASS_NAME, false, null);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /**
     * Set default agent configuration via system properties before the agent starts.
     * These are defaults that users can override via {@code -Dotel.*} system properties
     * or {@code OTEL_*} environment variables.
     *
     * <p>Disables server-side instrumentations to avoid deadlocks on macOS Apple Silicon.
     * Enables only HTTP client instrumentations for RestTemplate and WebClient tracing.</p>
     */
    private void setDefaultAgentConfig() {
        // The runtime-attach library requires the call to originate from the JVM's
        // main thread/main method by default. When a Spring Boot application is run
        // from a fat jar, the launcher main method is at the bottom of the stack,
        // not the user's main method, so the default guard rejects the attachment.
        // Disable the guard so runtime attach works consistently for Spring Boot apps.
        setIfNotSet("otel.javaagent.testing.runtime-attach.main-method-check", "false");

        setIfNotSet("otel.instrumentation.common.default.enabled", "false");
        setIfNotSet("otel.instrumentation.httpclient.enabled", "true");
        setIfNotSet("otel.instrumentation.reactor-netty-client.enabled", "true");
        setIfNotSet("otel.instrumentation.spring-web.enabled", "false");
        setIfNotSet("otel.instrumentation.tomcat.enabled", "false");

        String pluginPath = JarResolver.resolveJarFromClasspath("otel-netty-plugin");
        if (pluginPath != null) {
            setIfNotSet("otel.javaagent.extensions", pluginPath);
        } else {
            log.warn("otel-netty-plugin extension JAR was not found on the classpath or bundled in the SDK; "
                    + "WebClient/Netty body capture will not be available.");
        }

        setIfNotSet("otel.service.name", "integration-api");
        setIfNotSet("otel.exporter.otlp.protocol", "grpc");
        setIfNotSet("otel.exporter.otlp.endpoint", "http://localhost:4317");
        setIfNotSet("otel.logs.exporter", "logging");
        setIfNotSet("otel.metrics.exporter", "none");
        setIfNotSet("otel.traces.exporter", "otlp");
    }

    private void setIfNotSet(String key, String value) {
        if (System.getProperty(key) == null) {
            System.setProperty(key, value);
        }
    }
}
