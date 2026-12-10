package com.csitos.auth.service;

import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private static final SecretKey SIGNING_KEY = Keys.hmacShaKeyFor(new byte[32]);
    private static final String SECRET = Encoders.BASE64.encode(SIGNING_KEY.getEncoded());

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(SECRET, 60_000);
    }

    @Test
    void acceptsValidTokenAndExtractsEmail() {
        String token = jwtService.generateToken(
                new User("Test User", "test@example.com", "hashed-password", Role.STUDENT)
        );

        assertTrue(jwtService.isTokenValid(token));
        assertEquals("test@example.com", jwtService.extractEmail(token));
    }

    @Test
    void rejectsExpiredToken() {
        String token = createToken(SIGNING_KEY, new Date(0), new Date(1));

        assertFalse(jwtService.isTokenValid(token));
        assertNull(jwtService.extractEmail(token));
    }

    @Test
    void rejectsMalformedToken() {
        assertFalse(jwtService.isTokenValid("not-a-jwt"));
        assertNull(jwtService.extractEmail("not-a-jwt"));
    }

    @Test
    void rejectsTokenSignedWithDifferentSecret() {
        SecretKey wrongKey = Keys.hmacShaKeyFor(new byte[]{
                1, 2, 3, 4, 5, 6, 7, 8,
                9, 10, 11, 12, 13, 14, 15, 16,
                17, 18, 19, 20, 21, 22, 23, 24,
                25, 26, 27, 28, 29, 30, 31, 32
        });
        String token = createToken(wrongKey, new Date(System.currentTimeMillis() - 1_000),
                new Date(System.currentTimeMillis() + 60_000));

        assertFalse(jwtService.isTokenValid(token));
        assertNull(jwtService.extractEmail(token));
    }

    private String createToken(SecretKey key, Date issuedAt, Date expiration) {
        return Jwts.builder()
                .subject("test@example.com")
                .issuedAt(issuedAt)
                .expiration(expiration)
                .signWith(key)
                .compact();
    }
}
