package com.dib.tracing;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for OpenTelemetry + Jaeger tracing.
 *
 * <p>All properties are prefixed with {@code oteljaeger}. Properties that map to
 * {@code otel.*} system properties are applied to the OTel Java agent before it is
 * attached at runtime.</p>
 */
@ConfigurationProperties(prefix = "oteljaeger")
public class OtelJaegerProperties {

	/**
	 * Enable or disable the tracing library.
	 */
	private boolean enabled = true;

	/**
	 * The service name reported to Jaeger.
	 */
	private String serviceName = "oteljaeger";

	/**
	 * The OTLP exporter endpoint URL (full URL with path).
	 * This is converted to a base URL when configuring the agent.
	 */
	private String exporterEndpoint = "http://localhost:4318/v1/traces";

	/**
	 * OTLP protocol: {@code http/protobuf} or {@code grpc}.
	 */
	private String exporterProtocol = "http/protobuf";

	/**
	 * Trace exporter: {@code otlp}, {@code none}, {@code jaeger}, etc.
	 */
	private String tracesExporter = "otlp";

	/**
	 * Metrics exporter: {@code none}, {@code otlp}, {@code prometheus}, etc.
	 */
	private String metricsExporter = "none";

	/**
	 * Logs exporter: {@code none}, {@code otlp}, etc.
	 */
	private String logsExporter = "none";

	/**
	 * Exporter timeout in seconds.
	 */
	private int exporterTimeoutSeconds = 10;

	/**
	 * Enable Tomcat server instrumentation. Disabled by default with runtime attach
	 * to avoid classloader conflicts during embedded Tomcat startup.
	 */
	private boolean instrumentationTomcatEnabled = false;

	/**
	 * Enable Servlet instrumentation. Disabled by default with runtime attach.
	 */
	private boolean instrumentationServletEnabled = false;

	/**
	 * Enable Reactor Netty (WebClient/HttpClient) instrumentation.
	 */
	private boolean instrumentationNettyEnabled = true;

	/**
	 * Enable Project Reactor instrumentation for context propagation.
	 */
	private boolean instrumentationReactorEnabled = true;

	/**
	 * Whether to capture request headers in traces.
	 */
	private boolean captureHeaders = true;

	/**
	 * Whether to capture request/response bodies in traces.
	 */
	private boolean captureBodies = true;

	/**
	 * Maximum body size to capture (in bytes). -1 for unlimited.
	 */
	private int maxBodySize = 65536;

	/**
	 * Enable MyBatis SQL query tracing.
	 */
	private boolean traceMyBatis = true;

	/**
	 * Enable Kafka producer/consumer tracing.
	 */
	private boolean traceKafka = true;

	/**
	 * Enable Spring Kafka tracing.
	 */
	private boolean traceSpringKafka = true;

	/**
	 * Enable AWS SDK (S3, etc.) tracing.
	 */
	private boolean traceAwsSdk = true;

	/**
	 * Enable external API tracing (WeConnector/WeExterface).
	 */
	private boolean traceExternalApi = true;

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public String getServiceName() {
		return serviceName;
	}

	public void setServiceName(String serviceName) {
		this.serviceName = serviceName;
	}

	public String getExporterEndpoint() {
		return exporterEndpoint;
	}

	public void setExporterEndpoint(String exporterEndpoint) {
		this.exporterEndpoint = exporterEndpoint;
	}

	public String getExporterProtocol() {
		return exporterProtocol;
	}

	public void setExporterProtocol(String exporterProtocol) {
		this.exporterProtocol = exporterProtocol;
	}

	public String getTracesExporter() {
		return tracesExporter;
	}

	public void setTracesExporter(String tracesExporter) {
		this.tracesExporter = tracesExporter;
	}

	public String getMetricsExporter() {
		return metricsExporter;
	}

	public void setMetricsExporter(String metricsExporter) {
		this.metricsExporter = metricsExporter;
	}

	public String getLogsExporter() {
		return logsExporter;
	}

	public void setLogsExporter(String logsExporter) {
		this.logsExporter = logsExporter;
	}

	public int getExporterTimeoutSeconds() {
		return exporterTimeoutSeconds;
	}

	public void setExporterTimeoutSeconds(int exporterTimeoutSeconds) {
		this.exporterTimeoutSeconds = exporterTimeoutSeconds;
	}

	public boolean isInstrumentationTomcatEnabled() {
		return instrumentationTomcatEnabled;
	}

	public void setInstrumentationTomcatEnabled(boolean instrumentationTomcatEnabled) {
		this.instrumentationTomcatEnabled = instrumentationTomcatEnabled;
	}

	public boolean isInstrumentationServletEnabled() {
		return instrumentationServletEnabled;
	}

	public void setInstrumentationServletEnabled(boolean instrumentationServletEnabled) {
		this.instrumentationServletEnabled = instrumentationServletEnabled;
	}

	public boolean isInstrumentationNettyEnabled() {
		return instrumentationNettyEnabled;
	}

	public void setInstrumentationNettyEnabled(boolean instrumentationNettyEnabled) {
		this.instrumentationNettyEnabled = instrumentationNettyEnabled;
	}

	public boolean isInstrumentationReactorEnabled() {
		return instrumentationReactorEnabled;
	}

	public void setInstrumentationReactorEnabled(boolean instrumentationReactorEnabled) {
		this.instrumentationReactorEnabled = instrumentationReactorEnabled;
	}

	public boolean isCaptureHeaders() {
		return captureHeaders;
	}

	public void setCaptureHeaders(boolean captureHeaders) {
		this.captureHeaders = captureHeaders;
	}

	public boolean isCaptureBodies() {
		return captureBodies;
	}

	public void setCaptureBodies(boolean captureBodies) {
		this.captureBodies = captureBodies;
	}

	public int getMaxBodySize() {
		return maxBodySize;
	}

	public void setMaxBodySize(int maxBodySize) {
		this.maxBodySize = maxBodySize;
	}

	public boolean isTraceMyBatis() {
		return traceMyBatis;
	}

	public void setTraceMyBatis(boolean traceMyBatis) {
		this.traceMyBatis = traceMyBatis;
	}

	public boolean isTraceKafka() {
		return traceKafka;
	}

	public void setTraceKafka(boolean traceKafka) {
		this.traceKafka = traceKafka;
	}

	public boolean isTraceSpringKafka() {
		return traceSpringKafka;
	}

	public void setTraceSpringKafka(boolean traceSpringKafka) {
		this.traceSpringKafka = traceSpringKafka;
	}

	public boolean isTraceAwsSdk() {
		return traceAwsSdk;
	}

	public void setTraceAwsSdk(boolean traceAwsSdk) {
		this.traceAwsSdk = traceAwsSdk;
	}
}
