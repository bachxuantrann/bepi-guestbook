package dev.onlybepi.guestbook.security;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Đọc role Keycloak trong token thành {@code ROLE_*} để {@code hasRole(...)} khớp (docs/auth-rules.md mục 5 của OnlyBepi).
 *
 * <ul>
 *   <li>{@code realm_access.roles} → {@code ROLE_admin}, {@code ROLE_user}
 *   <li>{@code resource_access.<clientId>.roles} → client role, chỉ của <b>chính</b> API này; role của client khác bị bỏ qua
 * </ul>
 */
public class KeycloakRoleConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    private final String clientId;

    public KeycloakRoleConverter(String clientId) {
        this.clientId = clientId;
    }

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        Set<GrantedAuthority> authorities = new LinkedHashSet<>();
        rolesIn(jwt.getClaim("realm_access")).forEach(r -> authorities.add(toAuthority(r)));
        Object resourceAccess = jwt.getClaim("resource_access");
        if (resourceAccess instanceof Map<?, ?> clients) {
            rolesIn(clients.get(clientId)).forEach(r -> authorities.add(toAuthority(r)));
        }
        return authorities;
    }

    private static List<String> rolesIn(Object access) {
        if (access instanceof Map<?, ?> map && map.get("roles") instanceof Collection<?> roles) {
            return roles.stream()
                    .filter(String.class::isInstance)
                    .map(String.class::cast)
                    .toList();
        }
        return List.of();
    }

    private static GrantedAuthority toAuthority(String role) {
        return new SimpleGrantedAuthority("ROLE_" + role);
    }
}
