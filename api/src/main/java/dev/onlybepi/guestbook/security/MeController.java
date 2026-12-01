package dev.onlybepi.guestbook.security;

import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Người đang đăng nhập, đọc từ token (không gọi Keycloak).
 * {@code sub} là khoá định danh; tên, email chỉ để hiển thị (docs/auth-rules.md mục 4 của OnlyBepi).
 */
@RestController
class MeController {

    record Me(String sub, String username, String name, String email, List<String> roles) {}

    @GetMapping("/api/me")
    Me me(@AuthenticationPrincipal Jwt jwt, Authentication authentication) {
        List<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring("ROLE_".length()))
                .sorted()
                .toList();
        return new Me(
                jwt.getSubject(),
                jwt.getClaimAsString("preferred_username"),
                jwt.getClaimAsString("name"),
                jwt.getClaimAsString("email"),
                roles);
    }
}
