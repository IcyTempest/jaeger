package com.dib.tracing;

import org.springframework.context.annotation.Import;

import java.lang.annotation.*;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Import(TracingAutoConfiguration.class)
public @interface EnableTracing {
}
