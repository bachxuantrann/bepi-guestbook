package dev.onlybepi.guestbook.revocation;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Chặn token của người đã bị khoá, xoá hoặc "đăng xuất mọi thiết bị" ở OnlyBepi (bản copy, sau này vào Bepi SDK).
 * Chạy sau bước kiểm tra JWT: {@code sub} có trong danh sách và {@code iat} trước thời điểm chặn → 401.
 * Không đăng ký thành bean (Spring Boot sẽ gắn bean Filter vào chuỗi servlet); SecurityConfig tự tạo.
 */
public class RevokedSubjectFilter extends OncePerRequestFilter {

    private final RevocationList revocations;
    private final AuthenticationEntryPoint entryPoint;

    public RevokedSubjectFilter(RevocationList revocations, AuthenticationEntryPoint entryPoint) {
        this.revocations = revocations;
        this.entryPoint = entryPoint;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken token
                && token.getToken().getSubject() != null
                && revocations.isRevoked(
                        token.getToken().getSubject(), token.getToken().getIssuedAt())) {
            SecurityContextHolder.clearContext();
            entryPoint.commence(request, response, new InvalidBearerTokenException("Token đã bị thu hồi"));
            return;
        }
        chain.doFilter(request, response);
    }
}
