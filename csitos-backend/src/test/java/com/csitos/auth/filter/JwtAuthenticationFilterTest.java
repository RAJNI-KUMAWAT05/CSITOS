package com.csitos.auth.filter;

import com.csitos.auth.service.CsitosUserDetails;
import com.csitos.auth.service.CsitosUserDetailsService;
import com.csitos.auth.service.JwtService;
import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.mock.web.MockFilterChain;

import javax.crypto.SecretKey;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtAuthenticationFilterTest {

    private static final SecretKey SIGNING_KEY = Keys.hmacShaKeyFor(new byte[32]);
    private static final String SECRET = Encoders.BASE64.encode(SIGNING_KEY.getEncoded());

    private JwtService jwtService;
    private CsitosUserDetailsService userDetailsService;
    private JwtAuthenticationFilter filter;
    private MockHttpServletRequest request;
    private MockHttpServletResponse response;
    private MockFilterChain chain;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        jwtService = new JwtService(SECRET, 60_000);
        userDetailsService = mock(CsitosUserDetailsService.class);
        filter = new JwtAuthenticationFilter(jwtService, userDetailsService);
        request = new MockHttpServletRequest();
        response = new MockHttpServletResponse();
        chain = new MockFilterChain();
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void validJwtCreatesAuthenticatedSecurityContext() throws Exception {
        User user = new User("Test User", "test@example.com", "hashed-password", Role.STUDENT);
        when(userDetailsService.loadUserByUsername("test@example.com"))
                .thenReturn(new CsitosUserDetails(user));
        request.addHeader("Authorization", "Bearer " + validToken());

        filter.doFilter(request, response, chain);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertTrue(authentication.isAuthenticated());
        assertEquals("test@example.com", authentication.getName());
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_STUDENT")));
    }

    @Test
    void invalidJwtIsNotAuthenticated() throws Exception {
        request.addHeader("Authorization", "Bearer malformed-token");

        filter.doFilter(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void expiredJwtIsNotAuthenticated() throws Exception {
        request.addHeader("Authorization", "Bearer " + expiredToken());

        filter.doFilter(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void missingTokenContinuesThroughFilterChain() throws Exception {
        filter.doFilter(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertTrue(chain.getRequest() == request);
    }

    @Test
    void disabledUserIsNotAuthenticated() throws Exception {
        User user = new User("Test User", "test@example.com", "hashed-password", Role.STUDENT);
        user.setEnabled(false);
        when(userDetailsService.loadUserByUsername("test@example.com"))
                .thenReturn(new CsitosUserDetails(user));
        request.addHeader("Authorization", "Bearer " + validToken());

        filter.doFilter(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void unknownUserTokenContinuesUnauthenticated() throws Exception {
        when(userDetailsService.loadUserByUsername("test@example.com"))
                .thenThrow(new UsernameNotFoundException("User not found"));
        request.addHeader("Authorization", "Bearer " + validToken());

        filter.doFilter(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    private String validToken() {
        return jwtService.generateToken(
                new User("Test User", "test@example.com", "hashed-password", Role.STUDENT)
        );
    }

    private String expiredToken() {
        return Jwts.builder()
                .subject("test@example.com")
                .issuedAt(new Date(0))
                .expiration(new Date(1))
                .signWith(SIGNING_KEY)
                .compact();
    }
}
