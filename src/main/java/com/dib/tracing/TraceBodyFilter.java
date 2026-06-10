package com.dib.tracing;

import com.fasterxml.jackson.databind.JsonNode;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;


public class TraceBodyFilter extends OncePerRequestFilter {
    private static final ObjectMapper mapper = new ObjectMapper();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        ContentCachingRequestWrapper wrappedRequest = (request instanceof ContentCachingRequestWrapper)? (ContentCachingRequestWrapper) request :  new ContentCachingRequestWrapper(request);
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
            String uri = request.getRequestURI();
            String method = request.getMethod();

            span.setAttribute("http.request.method", method);
            span.setAttribute("http.request.uri", uri);
            span.setAttribute("http.request.remoteAddr", request.getRemoteAddr());

            if (!Objects.equals(requestBody, "")) {
                span.addEvent("Request", Attributes.of(
                        AttributeKey.stringKey("Body"),requestBody,
                        AttributeKey.stringKey("params"), String.valueOf(request.getQueryString())
                ));

                span.setAttribute("http.request.body", requestBody);
                addAttributes(requestBody, uri, method, span);
            }
            if (!Objects.equals(responseBody, "")) {
                span.addEvent("Response", Attributes.of(
                        AttributeKey.stringKey("Body"), responseBody
                ));
            }
        }
        wrappedResponse.copyBodyToResponse();
    }

    private void addAttributes(String requestBody, String uri, String method, Span span){
        try{
            JsonNode root = mapper.readTree(requestBody);
            JsonNode header = root.path("header");
            if (!header.isMissingNode()){
                String messageId = header.path("messageID").asText(null);
                String serviceId = header.path("serviceID").asText(null);
                String appBuildVersion = header.path("appBuildVersion").asText(null);
                String userId = header.path("userID").asText(null);
                String customerNo = header.path("customerNo").asText(null);
                String bankingServiceId = header.path("bankingServiceID").asText(null);
                String appVersion = header.path("appVersion").asText(null);
                String channelTypeCode = header.path("channelTypeCode").asText(null);
                String devicebrand = header.path("devicebrand").asText(null);
                String deviceId = header.path("deviceID").asText(null);
                String locale = header.path("locale").asText(null);

                span.setAttribute("customerNo", customerNo);
                span.setAttribute("userId", userId);
                span.setAttribute("serviceId", serviceId);
                span.setAttribute("messageId", messageId);
                span.setAttribute("deviceId", deviceId);
                span.setAttribute("appBuildVersion", appBuildVersion);
                span.setAttribute("appVersion", appVersion);
                span.setAttribute("channelTypeCode", channelTypeCode);
                span.setAttribute("devicebrand", devicebrand);
                span.setAttribute("locale", locale);
                span.setAttribute("bankingServiceId", bankingServiceId);

                if (!uri.isEmpty() && Objects.equals(method, "POST")){
                    span.updateName(String.format("%s %s/%s", method, uri, serviceId));
                }
            }
        }
        catch(Exception e){
            e.printStackTrace();
        }
    }

    private String truncate(String body){
        if (body == null) return null;
        return body.length() > 5000? body.substring(0, 5000) + "...(truncated)" : body;
    }
}

