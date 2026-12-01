package dev.onlybepi.guestbook.message;

import java.util.Collection;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Người đang xem hoặc thao tác, lấy từ token Spring đã kiểm tra.
 *
 * @param sub khoá định danh (claim {@code sub})
 * @param displayName tên hiện cạnh lời nhắn
 * @param moderator có realm role {@code admin} hoặc client role {@code moderator} của guestbook-api: xoá được mọi lời nhắn
 */
record Viewer(String sub, String displayName, boolean moderator) {

    private static final Set<String> MODERATOR_ROLES = Set.of("ROLE_admin", "ROLE_moderator");

    /** Null khi chưa đăng nhập (endpoint công khai). */
    static Viewer from(Authentication authentication) {
        if (!(authentication instanceof JwtAuthenticationToken token)) {
            return null;
        }
        Jwt jwt = token.getToken();
        String name =
                firstNonBlank(jwt.getClaimAsString("name"), jwt.getClaimAsString("preferred_username"), "Ẩn danh");
        return new Viewer(jwt.getSubject(), truncate(name, 100), isModerator(token.getAuthorities()));
    }

    boolean canDelete(Message message) {
        return moderator || sub.equals(message.getOwnerId());
    }

    private static boolean isModerator(Collection<GrantedAuthority> authorities) {
        return authorities.stream().map(GrantedAuthority::getAuthority).anyMatch(MODERATOR_ROLES::contains);
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.strip();
            }
        }
        return "";
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
