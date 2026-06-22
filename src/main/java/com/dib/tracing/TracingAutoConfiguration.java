package com.dib.tracing;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnWebApplication
@ConditionalOnClass(name = "javax.servlet.Filter")
public class TracingAutoConfiguration {

    @Bean
    @ConditionalOnClass(name = "org.springframework.web.filter.OncePerRequestFilter")
    public FilterRegistrationBean<TraceBodyFilter> traceBodyFilter() {
        FilterRegistrationBean<TraceBodyFilter> registrationBean = new FilterRegistrationBean<>();
        registrationBean.setFilter(new TraceBodyFilter());
        registrationBean.addUrlPatterns("/*");
        registrationBean.setOrder(100);
        return registrationBean;
    }
}
