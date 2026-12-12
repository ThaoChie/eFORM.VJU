package vn.edu.drl.backend.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtAndSecurityTest {

    private JwtUtil jwtUtil;
    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", "defaultSecretKeyForDevelopmentMustBeLongEnoughToWorkProperly123456");
        ReflectionTestUtils.setField(jwtUtil, "expiration", 3600000L);
        filter = new JwtAuthenticationFilter(jwtUtil);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void jwtUtil_GenerateAndExtractClaims() {
        String token = jwtUtil.generateToken(42L, "DEAN", 10L, 20L);
        assertNotNull(token);

        Claims claims = jwtUtil.extractAllClaims(token);
        assertEquals("42", claims.getSubject());
        assertEquals("DEAN", claims.get("role"));
        assertEquals(10, ((Number) claims.get("deptId")).intValue());
        assertEquals(20, ((Number) claims.get("classId")).intValue());
    }

    @Test
    void filter_ValidBearerToken_SetsAuthentication() throws Exception {
        String token = jwtUtil.generateToken(7L, "ADMIN", null, null);
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(req, res, chain);

        verify(chain).doFilter(req, res);
        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(7L, SecurityUtils.getCurrentUserId());
    }

    @Test
    void filter_MissingOrInvalidToken_DoesNotSetAuthentication() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest();
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(req, res, chain);
        assertNull(SecurityUtils.getCurrentUserId());

        req.addHeader("Authorization", "Bearer invalid.jwt.token");
        filter.doFilter(req, res, chain);
        assertNull(SecurityContextHolder.getContext().getAuthentication());

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("not-a-long", null, List.of()));
        assertNull(SecurityUtils.getCurrentUserId());
    }
}
