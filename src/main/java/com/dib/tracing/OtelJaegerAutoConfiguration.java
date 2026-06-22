package com.dib.tracing;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Tracer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;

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
			log.info("OTel Java agent active. Using agent-provided OpenTelemetry.");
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

	// Creates a server span when the agent's Tomcat instrumentation is disabled
	@Bean
	@ConditionalOnMissingBean(OpenTelemetryFilter.class)
	public FilterRegistrationBean<OpenTelemetryFilter> openTelemetryFilter(Tracer tracer, OtelJaegerProperties properties) {
		FilterRegistrationBean<OpenTelemetryFilter> registration = new FilterRegistrationBean<>();
		registration.setFilter(new OpenTelemetryFilter(tracer, properties));
		registration.addUrlPatterns("/*");
		registration.setOrder(1);
		return registration;
	}

	// WebClient filter for non-agent mode
	@Bean
	@ConditionalOnMissingBean(ExchangeFilterFunction.class)
	@ConditionalOnClass(WebClient.class)
	@Conditional(WhenAgentInactiveCondition.class)
	public ExchangeFilterFunction webClientFilter(Tracer tracer, OtelJaegerProperties properties) {
		return new WebClientFilter(tracer, properties);
	}

	@Bean
	@ConditionalOnMissingBean(WebClient.Builder.class)
	@ConditionalOnClass(WebClient.class)
	public WebClient.Builder webClientBuilder(ObjectProvider<ExchangeFilterFunction> filterProvider) {
		WebClient.Builder builder = WebClient.builder();
		filterProvider.ifAvailable(builder::filter);
		return builder;
	}

	@Bean
	@ConditionalOnMissingBean
	@ConditionalOnClass(WebClient.class)
	public WebClient webClient(ObjectProvider<WebClient.Builder> builderProvider) {
		WebClient.Builder builder = builderProvider.getIfAvailable();
		if (builder == null) {
			builder = WebClient.builder();
		}
		return builder.build();
	}

	// Injects WebClient filter into WebClient beans (for on-demand clients in non-agent mode)
	@Bean
	@ConditionalOnClass(WebClient.class)
	@Conditional(WhenAgentInactiveCondition.class)
	public BeanPostProcessor webClientFilterInjector(ObjectProvider<ExchangeFilterFunction> filterProvider) {
		return new BeanPostProcessor() {
			@Override
			public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
				if (bean instanceof WebClient) {
					ExchangeFilterFunction filter = filterProvider.getIfAvailable();
					if (filter != null) {
						return ((WebClient) bean).mutate().filter(filter).build();
					}
				}
				return bean;
			}
		};
	}

	// Body capture when agent IS active (agent creates spans but doesn't capture bodies)
	@Bean
	@Conditional(WhenAgentActiveCondition.class)
	public WebClientBodyCaptureFilter webClientBodyCaptureFilter(OtelJaegerProperties properties) {
		return new WebClientBodyCaptureFilter(properties);
	}

	// WeConnector injection: scans WeConnectorFactory beans and injects filter into WebClient fields
	@Bean
	@Conditional(WhenAgentInactiveCondition.class)
	@ConditionalOnClass(name = "com.we3rother.connector.factory.WeConnectorFactory")
	public WeConnectorWebClientInjector weConnectorWebClientInjector(ObjectProvider<ExchangeFilterFunction> filterProvider) {
		ExchangeFilterFunction filter = filterProvider.getIfAvailable();
		if (filter != null) {
			return new WeConnectorWebClientInjector(filter);
		}
		return null;
	}

	@Bean
	@Conditional(WhenAgentActiveCondition.class)
	@ConditionalOnClass(name = "com.we3rother.connector.factory.WeConnectorFactory")
	public WeConnectorBodyCaptureInjector weConnectorBodyCaptureInjector(ObjectProvider<WebClientBodyCaptureFilter> filterProvider) {
		WebClientBodyCaptureFilter filter = filterProvider.getIfAvailable();
		if (filter != null) {
			return new WeConnectorBodyCaptureInjector(filter);
		}
		return null;
	}

	private static boolean isAgentActive() {
		return "true".equals(System.getProperty(RuntimeAttachRunListener.AGENT_ACTIVE_PROPERTY));
	}
}
