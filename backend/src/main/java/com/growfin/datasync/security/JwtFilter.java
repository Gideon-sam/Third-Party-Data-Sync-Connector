package com.growfin.datasync.security;

import com.growfin.datasync.service.JwtService;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Runs before every request. A good token means the user is logged in. */
@Component
public class JwtFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtFilter.class);

    private final JwtService jwtService;

    public JwtFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            logIn(header.substring("Bearer ".length()));
        }
        chain.doFilter(request, response);
    }

    private void logIn(String token) {
        try {
            String username = jwtService.getUsername(token);
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(username, null, List.of()));
        } catch (JwtException | IllegalArgumentException e) {
            // Not logged in, so SecurityConfig replies with 401. Never log the token
            log.warn("Token refused: {}", e.getClass().getSimpleName());
        }
    }
    /*
     * Principal: gideon
     * Credentials: null
     * Authorities: []
     */
}
