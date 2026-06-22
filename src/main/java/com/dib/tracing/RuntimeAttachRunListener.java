package com.dib.tracing;

import io.opentelemetry.contrib.attach.RuntimeAttach;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ConfigurableBootstrapContext;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringApplicationRunListener;

import java.io.File;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public class RuntimeAttachRunListener implements SpringApplicationRunListener {

    private static final Logger log = LoggerFactory.getLogger(RuntimeAttachRunListener.class);

    public static final String AGENT_ACTIVE_PROPERTY = "oteljaeger.agent.active";
    private static final String AGENT_CLASS_NAME = "io.opentelemetry.javaagent.OpenTelemetryAgent";

    private final String[] args;

    public RuntimeAttachRunListener(SpringApplication application, String[] args) {
        this.args = args;
    }

    @Override
    public void starting(ConfigurableBootstrapContext bootstrapContext) {
        setIfNotSet("otel.javaagent.testing.runtime-attach.main-method-check", "false");

        if (isAgentAlreadyAttached()) {
            log.info("OpenTelemetry Java agent already attached (e.g. via -javaagent).");
            System.setProperty(AGENT_ACTIVE_PROPERTY, "true");
            return;
        }

        parseArgs();
        setDefaultAgentConfig();

        log.info("Attempting runtime attach of OpenTelemetry Java agent...");
        try {
            RuntimeAttach.attachJavaagentToCurrentJvm();
            System.setProperty(AGENT_ACTIVE_PROPERTY, "true");
            log.info("OpenTelemetry Java agent attached successfully.");
        } catch (Exception e) {
            System.setProperty(AGENT_ACTIVE_PROPERTY, "false");
            log.warn("Failed to attach OTel agent at runtime. "
                    + "Manual instrumentation beans will handle tracing. Error: {}", e.getMessage());
        }
    }

    /**
     * Default agent configuration.
     *
     * Server-side instrumentations (tomcat, servlet, spring-web, spring-webmvc)
     * are disabled at runtime attach to avoid classloader conflicts.
     * The manual OpenTelemetryFilter servlet filter creates server spans instead.
     *
     * Client instrumentations are enabled with the correct OTel property keys.
     */
    private void setDefaultAgentConfig() {
        setIfNotSet("otel.instrumentation.common.default.enabled", "false");

        // HTTP client instrumentations (correct OTel Java Agent property keys)
        setIfNotSet("otel.instrumentation.http-url-connection.enabled", "true");
        setIfNotSet("otel.instrumentation.apache-httpclient-4.0.enabled", "true");
        setIfNotSet("otel.instrumentation.apache-httpclient-5.0.enabled", "true");
        setIfNotSet("otel.instrumentation.reactor-netty.enabled", "true");
        setIfNotSet("otel.instrumentation.spring-webflux.enabled", "true");

        // Server-side always disabled at runtime attach to avoid classloader conflicts
        setIfNotSet("otel.instrumentation.spring-web.enabled", "false");
        setIfNotSet("otel.instrumentation.spring-webmvc.enabled", "false");
        setIfNotSet("otel.instrumentation.tomcat.enabled", "false");
        setIfNotSet("otel.instrumentation.servlet.enabled", "false");

        // Custom Netty body-capture extension
        setIfNotSet("otel.instrumentation.webclient-body-capture.enabled", "true");
        setIfNotSet("otel.instrumentation.reactor-netty-capture.enabled", "true");

        // Exporter defaults
        setIfNotSet("otel.service.name", "jaeger-app");
        setIfNotSet("otel.exporter.otlp.protocol", "http/protobuf");
        setIfNotSet("otel.exporter.otlp.endpoint", "http://localhost:4318");
        setIfNotSet("otel.traces.exporter", "otlp");
        setIfNotSet("otel.metrics.exporter", "none");
        setIfNotSet("otel.logs.exporter", "none");

        resolveExtensionJar();
    }

    private void resolveExtensionJar() {
        if (System.getProperty("otel.javaagent.extensions") != null) {
            return;
        }

        String extensionName = "otel-netty-plugin.jar";
        Path resolvedPath = null;

        try {
            URL runningJarUrl = getClass().getProtectionDomain().getCodeSource().getLocation();
            if (runningJarUrl != null) {
                File runningJar = new File(runningJarUrl.toURI());
                File siblingJar = new File(runningJar.getParentFile(), extensionName);
                if (siblingJar.exists()) {
                    resolvedPath = siblingJar.toPath();
                    log.info("Extension JAR found next to running JAR: {}", resolvedPath.toAbsolutePath());
                }
            }
        } catch (Exception e) {
            log.debug("Could not resolve extension JAR from location: {}", e.getMessage());
        }

        if (resolvedPath == null) {
            try (InputStream is = getClass().getClassLoader().getResourceAsStream(extensionName)) {
                if (is != null) {
                    resolvedPath = Files.createTempFile("otel-netty-plugin-", ".jar");
                    resolvedPath.toFile().deleteOnExit();
                    Files.copy(is, resolvedPath, StandardCopyOption.REPLACE_EXISTING);
                    log.info("Extension JAR extracted to: {}", resolvedPath.toAbsolutePath());
                }
            } catch (Exception e) {
                log.debug("Failed to extract extension JAR: {}", e.getMessage());
            }
        }

        if (resolvedPath == null) {
            try {
                String classpathPath = JarResolver.resolveJarFromClasspath("otel-netty-plugin");
                if (classpathPath != null) {
                    resolvedPath = new File(classpathPath).toPath();
                    log.info("Extension JAR resolved from classpath: {}", resolvedPath.toAbsolutePath());
                }
            } catch (Exception e) {
                log.debug("Extension JAR not found on classpath: {}", e.getMessage());
            }
        }

        if (resolvedPath != null) {
            System.setProperty("otel.javaagent.extensions", resolvedPath.toAbsolutePath().toString());
        } else {
            log.info("Extension JAR not found; proceeding without it.");
        }
    }

    private boolean isAgentAlreadyAttached() {
        try {
            Class.forName(AGENT_CLASS_NAME, false, null);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    private void parseArgs() {
        if (args == null) return;
        for (String arg : args) {
            if (arg != null && arg.startsWith("--oteljaeger.")) {
                int eq = arg.indexOf('=');
                if (eq > 0) {
                    String key = arg.substring(2, eq);
                    String value = arg.substring(eq + 1);
                    if (System.getProperty(key) == null) {
                        System.setProperty(key, value);
                    }
                }
            }
        }
    }

    private void setIfNotSet(String key, String value) {
        if (System.getProperty(key) == null) {
            System.setProperty(key, value);
        }
    }
}
