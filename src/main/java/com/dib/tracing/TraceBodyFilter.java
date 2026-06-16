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
import java.util.Iterator;
import java.util.Map;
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

            String requestBody = new String(wrappedRequest.getContentAsByteArray(), 0, Math.min(2024, wrappedRequest.getContentAsByteArray().length), StandardCharsets.UTF_8);
            String responseBody = new String(wrappedResponse.getContentAsByteArray(), 0, Math.min(2024, wrappedResponse.getContentAsByteArray().length), StandardCharsets.UTF_8);   String uri = request.getRequestURI();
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
                String serviceId = "";
                Iterator<Map.Entry<String, JsonNode>> fields = header.fields();

                int maxField = 20;
                int count = 0;
                while(fields.hasNext() && count < maxField){
                    Map.Entry<String, JsonNode> field = fields.next();
                    String key = field.getKey();
                    String value = field.getValue().asText(null);
                    if (Objects.equals(key, "serviceID")){
                        serviceId = value;
                    }

                    if(value.length() > 200){
                        value = value.substring(0, 200) + "...";
                    }
                    if(!value.isEmpty()){
                        span.setAttribute(key, value);
                    }
                    count++;
                }

                if (!uri.isEmpty() && Objects.equals(method, "POST")){
                    String newName = "";
                    if (uri.substring(uri.length()-1).contains("/")){
                        newName = String.format("%s %s%s", method, uri, serviceId);
                    }else{
                        newName = String.format("%s %s/%s", method, uri, serviceId);
                    }
                    span.updateName(newName);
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

