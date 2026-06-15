package com.example.switchgate.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class RequestLoggingFilter extends OncePerRequestFilter {

    private static final Set<String> SENSITIVE_HEADERS = Set.of("authorization", "cookie", "set-cookie", "x-api-key");
    private static final int MAX_BODY_LOG_LENGTH = 2000;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI();

        if (isActuatorPath(path)) {
            chain.doFilter(request, response);
            return;
        }

        String requestId = UUID.randomUUID().toString().replace("-", "");
        MDC.put("requestId", requestId);

        ContentCachingRequestWrapper wrappedRequest = new ContentCachingRequestWrapper(request);
        ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);

        long startNanos = System.nanoTime();

        try {
            logRequest(wrappedRequest);
            chain.doFilter(wrappedRequest, wrappedResponse);
        } finally {
            long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
            logResponse(wrappedResponse, elapsedMillis);
            wrappedResponse.copyBodyToResponse();
            MDC.clear();
        }
    }

    private void logRequest(ContentCachingRequestWrapper request) {
        Map<String, String> headers = sanitizedHeaders(request);

        log.info("--> {} {} [{}] headers={}",
                request.getMethod(),
                getRequestUri(request),
                request.getRemoteAddr(),
                headers);

        if (log.isTraceEnabled()) {
            byte[] body = request.getContentAsByteArray();
            if (body.length > 0) {
                String content = getBodyContent(body, request.getCharacterEncoding());
                log.trace("--> body={}", content);
            }
        }
    }

    private void logResponse(ContentCachingResponseWrapper response, long elapsedMillis) {
        int status = response.getStatus();

        if (status >= 500) {
            log.error("<-- {} ({}ms) body={}", status, elapsedMillis, responseBodySnippet(response));
        } else if (status >= 400) {
            log.warn("<-- {} ({}ms) body={}", status, elapsedMillis, responseBodySnippet(response));
        } else {
            log.info("<-- {} ({}ms)", status, elapsedMillis);
        }
    }

    private String responseBodySnippet(ContentCachingResponseWrapper response) {
        byte[] body = response.getContentAsByteArray();
        if (body.length == 0) return "";
        String content = getBodyContent(body, response.getCharacterEncoding());
        if (content.length() > MAX_BODY_LOG_LENGTH) {
            return content.substring(0, MAX_BODY_LOG_LENGTH) + "...";
        }
        return content;
    }

    private Map<String, String> sanitizedHeaders(HttpServletRequest request) {
        Map<String, String> result = new LinkedHashMap<>();
        Enumeration<String> names = request.getHeaderNames();
        while (names.hasMoreElements()) {
            String name = names.nextElement();
            if (SENSITIVE_HEADERS.contains(name.toLowerCase())) {
                result.put(name, "***");
            } else {
                result.put(name, request.getHeader(name));
            }
        }
        return result;
    }

    private static String getRequestUri(HttpServletRequest request) {
        String qs = request.getQueryString();
        return qs != null ? request.getRequestURI() + "?" + qs : request.getRequestURI();
    }

    private static String getBodyContent(byte[] body, String encoding) {
        try {
            return new String(body, encoding != null ? encoding : "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return new String(body);
        }
    }

    private boolean isActuatorPath(String path) {
        return path.startsWith("/actuator/");
    }
}
