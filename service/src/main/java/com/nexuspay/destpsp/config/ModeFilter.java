package com.nexuspay.destpsp.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ModeFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean testMode = "true".equalsIgnoreCase(request.getHeader("X-Test-Mode"));
        boolean demoMode = "true".equalsIgnoreCase(request.getHeader("X-Demo-Mode"));
        response.setHeader("X-Test-Mode", testMode ? "true" : "false");
        response.setHeader("X-Demo-Mode", demoMode ? "true" : "false");
        chain.doFilter(request, response);
    }
}
