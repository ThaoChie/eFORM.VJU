package vn.edu.drl.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import vn.edu.drl.backend.dao.UserRepository;
import vn.edu.drl.backend.model.User;

import java.io.IOException;
import java.util.Collections;
import java.util.Optional;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;

    @Autowired(required = false)
    private UserRepository userRepository;

    public JwtAuthenticationFilter(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    public void setUserRepository(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7);
        try {
            var claims = jwtUtil.extractAllClaims(token);
            Long userId = Long.valueOf(claims.getSubject());
            String role = claims.get("role", String.class);

            if (userRepository != null) {
                Optional<User> userOpt = userRepository.findById(userId);
                if (userOpt.isEmpty()) {
                    writeJsonError(response, HttpServletResponse.SC_UNAUTHORIZED, "ERR-005",
                            "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.");
                    return;
                }
                User user = userOpt.get();
                boolean isDisabled = (user.getStatus() != null && user.getStatus() == 0)
                        || Boolean.FALSE.equals(user.getIsActive());
                if (isDisabled) {
                    writeJsonError(response, HttpServletResponse.SC_UNAUTHORIZED, "ERR-003",
                            "Tài khoản của bạn đã bị vô hiệu hóa. Vui lòng liên hệ quản trị viên.");
                    return;
                }
                if (user.getPasswordChangedAt() != null) {
                    Object iatMsObj = claims.get("iatMs");
                    long issuedAtMs = (iatMsObj instanceof Number)
                            ? ((Number) iatMsObj).longValue()
                            : (claims.getIssuedAt() != null ? claims.getIssuedAt().getTime() : 0L);
                    if (issuedAtMs < user.getPasswordChangedAt().toEpochMilli()) {
                        writeJsonError(response, HttpServletResponse.SC_UNAUTHORIZED, "ERR-005",
                                "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.");
                        return;
                    }
                }
                if (user.getRole() != null) {
                    role = user.getRole().name();
                }
            }

            java.util.List<SimpleGrantedAuthority> authorities = role != null
                    ? java.util.List.of(
                        new SimpleGrantedAuthority(role),
                        new SimpleGrantedAuthority(role.startsWith("ROLE_") ? role : "ROLE_" + role)
                    )
                    : Collections.emptyList();

            UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                    userId, null, authorities);
            authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authToken);
        } catch (Exception e) {
            // Invalid token
        }
        filterChain.doFilter(request, response);
    }

    private void writeJsonError(HttpServletResponse response, int status, String code, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"success\":false,\"code\":\"" + code + "\",\"message\":\"" + message + "\"}");
    }
}
