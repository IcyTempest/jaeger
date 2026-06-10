package com.dib.tracing;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

public class TraceBodyFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        ContentCachingRequestWrapper wrappedRequest = (request instanceof ContentCachingRequestWrapper)? (ContentCachingRequestWrapper) request :  new ContentCachingRequestWrapper(request, 0);
        ContentCachingResponseWrapper wrappedResponse = (request instanceof ContentCachingResponseWrapper)? (ContentCachingResponseWrapper) response: new ContentCachingResponseWrapper(response);
        filterChain.doFilter(wrappedRequest, wrappedResponse);

        Span span = Span.current();
        if (span.isRecording()){
            int status = wrappedResponse.getStatus();
            if (status >= 400){
                span.setStatus(StatusCode.ERROR, "HTTP " + status);
            }

            String requestBody = new String(wrappedRequest.getContentAsByteArray(), StandardCharsets.UTF_8);
            String responseBody = new String(wrappedResponse.getContentAsByteArray(), StandardCharsets.UTF_8);

            span.setAttribute("http.request.method", request.getMethod());
            span.setAttribute("http.request.uri", request.getRequestURI());
            span.setAttribute("http.request.remoteAddr", request.getRemoteAddr());

            if (!Objects.equals(requestBody, "")) {
                span.addEvent("Request", Attributes.of(
                        AttributeKey.stringKey("Body"),requestBody,
                        AttributeKey.stringKey("params"), String.valueOf(request.getQueryString())
                ));
                span.setAttribute("http.request.body", requestBody);
            }
            if (!Objects.equals(responseBody, "")) {
                span.addEvent("Response", Attributes.of(
                        AttributeKey.stringKey("Body"), responseBody
                ));
            }
        }
        wrappedResponse.copyBodyToResponse();
    }
}

