package com.csitos.auth.filter;

import com.csitos.auth.service.CsitosUserDetailsService;
import com.csitos.auth.service.JwtService;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger logger = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final CsitosUserDetailsService userDetailsService;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            CsitosUserDetailsService userDetailsService
    ) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String authorizationHeader = request.getHeader("Authorization");
        boolean diagnoseFacultySubjectPost = "POST".equals(request.getMethod())
                && "/api/faculty-subjects".equals(request.getRequestURI());
        String authenticationOutcome = "not_checked";
        boolean invalidBearerToken = false;

        if (authorizationHeader != null
                && authorizationHeader.startsWith(BEARER_PREFIX)
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            String token = authorizationHeader.substring(BEARER_PREFIX.length()).trim();
            authenticationOutcome = token.isBlank() ? "empty_bearer_token" : "invalid_or_expired_token";

            if (jwtService.isTokenValid(token)) {
                authenticationOutcome = "valid_token_without_identity";
                String email = jwtService.extractEmail(token);
                if (email != null) {
                    try {
                        UserDetails userDetails = userDetailsService.loadUserByUsername(email);
                        if (userDetails.isEnabled()) {
                            Authentication authentication =
                                    new UsernamePasswordAuthenticationToken(
                                            userDetails,
                                            null,
                                            userDetails.getAuthorities()
                                    );
                            ((UsernamePasswordAuthenticationToken) authentication)
                                    .setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                            SecurityContextHolder.getContext().setAuthentication(authentication);
                            authenticationOutcome = "authenticated";
                        } else {
                            authenticationOutcome = "account_disabled";
                        }
                    } catch (UsernameNotFoundException ignored) {
                        authenticationOutcome = "account_not_found";
                        invalidBearerToken = true;
                        // A token for an account that no longer exists is not authenticated.
                    }
                } else {
                    invalidBearerToken = true;
                }
                if ("account_disabled".equals(authenticationOutcome)) invalidBearerToken = true;
            } else {
                invalidBearerToken = true;
            }
        } else if (authorizationHeader == null || !authorizationHeader.startsWith(BEARER_PREFIX)) {
            authenticationOutcome = "missing_or_malformed_bearer_header";
        } else if (SecurityContextHolder.getContext().getAuthentication() != null) {
            authenticationOutcome = "authentication_already_present";
        }

        if (invalidBearerToken) {
            response.setHeader("X-CSITOS-Auth-Invalid", "true");
        }

        if (diagnoseFacultySubjectPost) {
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            String authorities = authentication == null ? "none"
                    : authentication.getAuthorities().stream()
                            .map(Object::toString)
                            .sorted()
                            .collect(java.util.stream.Collectors.joining(","));
            logger.info("Faculty-subject POST authentication outcome={}, authorities={}",
                    authenticationOutcome, authorities);
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            if (diagnoseFacultySubjectPost) {
                logger.info("Faculty-subject POST completed with HTTP {}", response.getStatus());
            }
        }
    }
}
