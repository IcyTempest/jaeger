package com.dib.tracing;

import io.opentelemetry.contrib.attach.RuntimeAttach;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.ConfigurableBootstrapContext;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringApplicationRunListener;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

import java.io.File;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * SpringApplicationRunListener that programmatically attaches the OpenTelemetry Java agent
 * at application startup and bridges {@code oteljaeger.*} properties from {@code application.yml}
 * to the {@code otel.*} system properties the agent reads.
 *
 * <p>The agent is attached in {@link #starting(ConfigurableBootstrapContext)} (before any
 * application classes are loaded) rather than in {@code environmentPrepared()}. This avoids the
 * {@code BootDelegationInstrumentation$Holder} classloader errors that can occur when runtime
 * attach is performed after Tomcat/Webapp classloaders have already been initialized.</p>
 *
 * <p>{@code application.yml} is loaded manually here so the agent can be configured from YAML
 * even though the Spring {@link ConfigurableEnvironment} is not yet available. Profile-specific
 * files ({@code application-{profile}.yml}) are also loaded if {@code spring.profiles.active}
 * is supplied via a system property or environment variable.</p>
 */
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
		// The runtime-attach library requires the call to originate from the JVM's
		// main thread/main method by default. When a Spring Boot application is run
		// from a fat jar, the launcher main method is at the bottom of the stack,
		// not the user's main method, so the default guard rejects the attachment.
		// Disable the guard so runtime attach works consistently for Spring Boot apps.
		setIfNotSet("otel.javaagent.testing.runtime-attach.main-method-check", "false");

		if (isAgentAlreadyAttached()) {
			log.info("OpenTelemetry Java agent is already attached (e.g. via -javaagent).");
			System.setProperty(AGENT_ACTIVE_PROPERTY, "true");
			return;
		}

		// Parse --oteljaeger.* CLI arguments first so they take priority over YAML.
		parseArgs();

		// application.yml is not yet part of the Spring Environment, so load it manually
		// to configure the agent before it starts.
		Properties yamlProps = loadApplicationYaml();

		if (!getBoolean(yamlProps, "oteljaeger.enabled", true)) {
			log.info("oteljaeger.enabled=false; skipping OTel Java agent runtime attach.");
			System.setProperty(AGENT_ACTIVE_PROPERTY, "false");
			return;
		}

		// Disable all instrumentations by default, then opt in to the ones that are
		// known to work safely with runtime attach.
		setIfNotSet("otel.instrumentation.common.default.enabled", "false");

		// HTTP clients.
		setIfNotSet("otel.instrumentation.http-url-connection.enabled", "true");
		setIfNotSet("otel.instrumentation.apache-httpclient-4.0.enabled", "true");
		setIfNotSet("otel.instrumentation.apache-httpclient-5.0.enabled", "true");
		setIfNotSet("otel.instrumentation.reactor-netty.enabled",
				String.valueOf(getBoolean(yamlProps, "oteljaeger.instrumentation-netty-enabled", true)));
		setIfNotSet("otel.instrumentation.netty-4.1.enabled",
				String.valueOf(getBoolean(yamlProps, "oteljaeger.instrumentation-netty-enabled", true)));
		setIfNotSet("otel.instrumentation.spring-webflux.enabled",
				String.valueOf(getBoolean(yamlProps, "oteljaeger.instrumentation-netty-enabled", true)));
		setIfNotSet("otel.instrumentation.reactor.enabled",
				String.valueOf(getBoolean(yamlProps, "oteljaeger.instrumentation-reactor-enabled", true)));

		// Database / MyBatis.
		setIfNotSet("otel.instrumentation.jdbc.enabled", "true");
		setIfNotSet("otel.instrumentation.mybatis-3.2.enabled",
				String.valueOf(getBoolean(yamlProps, "oteljaeger.trace-mybatis", true)));

		// Optional scope instrumentations.
		setIfNotSet("otel.instrumentation.kafka.enabled",
				String.valueOf(getBoolean(yamlProps, "oteljaeger.trace-kafka", true)));
		setIfNotSet("otel.instrumentation.spring-kafka.enabled",
				String.valueOf(getBoolean(yamlProps, "oteljaeger.trace-spring-kafka", true)));
		setIfNotSet("otel.instrumentation.aws-sdk.enabled",
				String.valueOf(getBoolean(yamlProps, "oteljaeger.trace-aws-sdk", true)));

		// Server-side instrumentations are intentionally disabled with runtime attach
		// to avoid classloader errors during Tomcat startup. Enable them only when
		// attaching the agent via -javaagent at JVM startup.
		setIfNotSet("otel.instrumentation.spring-web.enabled", "false");
		setIfNotSet("otel.instrumentation.spring-webmvc.enabled", "false");
		setIfNotSet("otel.instrumentation.tomcat.enabled",
				String.valueOf(getBoolean(yamlProps, "oteljaeger.instrumentation-tomcat-enabled", false)));
		setIfNotSet("otel.instrumentation.servlet.enabled",
				String.valueOf(getBoolean(yamlProps, "oteljaeger.instrumentation-servlet-enabled", false)));

		// Make sure the custom Netty body-capture extension is enabled when common
		// default instrumentation is disabled.
		setIfNotSet("otel.instrumentation.webclient-body-capture.enabled", "true");
		setIfNotSet("otel.instrumentation.reactor-netty-capture.enabled", "true");

		// Exporter / service configuration.
		setIfNotSet("otel.traces.exporter", getString(yamlProps, "oteljaeger.traces-exporter", "otlp"));
		setIfNotSet("otel.metrics.exporter", getString(yamlProps, "oteljaeger.metrics-exporter", "none"));
		setIfNotSet("otel.logs.exporter", getString(yamlProps, "oteljaeger.logs-exporter", "none"));
		setIfNotSet("otel.exporter.otlp.protocol", getString(yamlProps, "oteljaeger.exporter-protocol", "http/protobuf"));

		if (System.getProperty("otel.service.name") == null && System.getenv("OTEL_SERVICE_NAME") == null) {
			String serviceName = getString(yamlProps, "oteljaeger.service-name", null);
			if (serviceName == null) {
				serviceName = getString(yamlProps, "spring.application.name", null);
			}
			if (serviceName == null) {
				serviceName = "oteljaeger";
			}
			System.setProperty("otel.service.name", serviceName);
		}

		if (System.getProperty("otel.exporter.otlp.endpoint") == null) {
			String endpoint = getString(yamlProps, "oteljaeger.exporter-endpoint", "http://localhost:4318/v1/traces");
			System.setProperty("otel.exporter.otlp.endpoint", toBaseUrl(endpoint));
		}

		// Resolve the custom otel-netty-plugin extension JAR.
		resolveExtensionJar();

		log.info("OTel agent config: service.name={}, endpoint={}, protocol={}, netty.enabled={}",
				System.getProperty("otel.service.name"),
				System.getProperty("otel.exporter.otlp.endpoint"),
				System.getProperty("otel.exporter.otlp.protocol"),
				System.getProperty("otel.instrumentation.reactor-netty.enabled"));

		try {
			log.info("Attempting runtime attach of OpenTelemetry Java agent...");
			RuntimeAttach.attachJavaagentToCurrentJvm();
			System.setProperty(AGENT_ACTIVE_PROPERTY, "true");
			log.info("OpenTelemetry Java agent attached successfully.");
		} catch (Exception e) {
			System.setProperty(AGENT_ACTIVE_PROPERTY, "false");
			log.warn("Failed to attach OpenTelemetry Java agent at runtime. "
					+ "Library-created HTTP client tracing may not work. "
					+ "Consider using -javaagent JVM argument instead. Error: {}", e.getMessage(), e);
		}
	}

	@Override
	public void environmentPrepared(ConfigurableBootstrapContext bootstrapContext, ConfigurableEnvironment environment) {
		// The agent is already attached and configured from application.yml in starting().
		// We intentionally do not re-configure the agent here because its SDK has already
		// initialized. This method is left as a hook for future use.
	}

	private boolean isAgentAlreadyAttached() {
		try {
			Class.forName(AGENT_CLASS_NAME, false, null);
			return true;
		} catch (ClassNotFoundException e) {
			return false;
		}
	}

	private Properties loadApplicationYaml() {
		List<Resource> resources = new ArrayList<>();

		ClassLoader cl = getClass().getClassLoader();
		if (cl.getResource("application.yml") != null) {
			resources.add(new ClassPathResource("application.yml", cl));
		}
		if (cl.getResource("application.yaml") != null) {
			resources.add(new ClassPathResource("application.yaml", cl));
		}

		String activeProfile = System.getProperty("spring.profiles.active");
		if (activeProfile == null) {
			activeProfile = System.getenv("SPRING_PROFILES_ACTIVE");
		}
		if (activeProfile != null && !activeProfile.trim().isEmpty()) {
			for (String profile : activeProfile.trim().split("\\s*,\\s*")) {
				if (cl.getResource("application-" + profile + ".yml") != null) {
					resources.add(new ClassPathResource("application-" + profile + ".yml", cl));
				}
				if (cl.getResource("application-" + profile + ".yaml") != null) {
					resources.add(new ClassPathResource("application-" + profile + ".yaml", cl));
				}
			}
		}

		if (resources.isEmpty()) {
			return new Properties();
		}

		try {
			YamlPropertiesFactoryBean factory = new YamlPropertiesFactoryBean();
			factory.setResources(resources.toArray(new Resource[0]));
			factory.afterPropertiesSet();
			Properties props = factory.getObject();
			return props != null ? props : new Properties();
		} catch (Exception e) {
			log.warn("Could not load application.yml for OTel agent configuration: {}", e.getMessage());
			return new Properties();
		}
	}

	private void resolveExtensionJar() {
		if (System.getProperty("otel.javaagent.extensions") != null) {
			return;
		}

		String extensionName = "otel-netty-plugin.jar";
		Path resolvedPath = null;

		// Strategy 1: look for the JAR on the filesystem next to the running JAR.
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
			log.debug("Could not resolve extension JAR from running JAR location: {}", e.getMessage());
		}

		// Strategy 2: extract from classpath resource to a temp file.
		if (resolvedPath == null) {
			try (InputStream is = getClass().getClassLoader().getResourceAsStream(extensionName)) {
				if (is != null) {
					resolvedPath = Files.createTempFile("otel-netty-plugin-", ".jar");
					resolvedPath.toFile().deleteOnExit();
					Files.copy(is, resolvedPath, StandardCopyOption.REPLACE_EXISTING);
					log.info("Extension JAR extracted to: {}", resolvedPath.toAbsolutePath());
				}
			} catch (Exception e) {
				log.warn("Failed to extract bundled extension JAR: {}", e.getMessage());
			}
		}

		// Strategy 3: search the classpath URLs (e.g. when running from an exploded build).
		if (resolvedPath == null) {
			String classpathPath = JarResolver.resolveJarFromClasspath("otel-netty-plugin");
			if (classpathPath != null) {
				resolvedPath = new File(classpathPath).toPath();
				log.info("Extension JAR resolved from classpath: {}", resolvedPath.toAbsolutePath());
			}
		}

		if (resolvedPath != null) {
			System.setProperty("otel.javaagent.extensions", resolvedPath.toAbsolutePath().toString());
		} else {
			log.warn("Extension JAR '{}' was not found; Netty body capture may not be available.", extensionName);
		}
	}

	private String getString(Properties props, String key, String defaultValue) {
		String value = props.getProperty(key);
		return value != null ? value : defaultValue;
	}

	private boolean getBoolean(Properties props, String key, boolean defaultValue) {
		String value = props.getProperty(key);
		if (value == null) {
			return defaultValue;
		}
		return Boolean.parseBoolean(value.trim());
	}

	private void setIfNotSet(String key, String value) {
		if (System.getProperty(key) == null) {
			System.setProperty(key, value);
		}
	}

	private String toBaseUrl(String endpoint) {
		try {
			URI uri = URI.create(endpoint);
			return uri.getScheme() + "://" + uri.getAuthority();
		} catch (Exception e) {
			log.warn("Invalid OTLP endpoint '{}'; falling back to http://localhost:4318", endpoint);
			return "http://localhost:4318";
		}
	}

	/**
	 * Parses {@code --oteljaeger.*=value} command-line arguments and sets them as system
	 * properties so they can override YAML values.
	 */
	private void parseArgs() {
		if (args == null) {
			return;
		}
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
}
