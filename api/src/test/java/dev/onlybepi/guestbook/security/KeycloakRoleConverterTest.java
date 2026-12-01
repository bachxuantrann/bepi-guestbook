package dev.onlybepi.guestbook.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class KeycloakRoleConverterTest {

    private final KeycloakRoleConverter converter = new KeycloakRoleConverter("guestbook-api");

    @Test
    void readsRealmRolesAndOwnClientRolesOnly() {
        Jwt jwt = jwt(Map.of(
                "realm_access", Map.of("roles", List.of("admin", "user")),
                "resource_access",
                        Map.of(
                                "guestbook-api", Map.of("roles", List.of("revocation-read")),
                                "bepi-notes-api", Map.of("roles", List.of("editor")))));

        assertThat(converter.convert(jwt))
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_admin", "ROLE_user", "ROLE_revocation-read");
    }

    @Test
    void tokenWithoutRolesHasNoAuthorities() {
        assertThat(converter.convert(jwt(Map.of("scope", "openid")))).isEmpty();
    }

    @Test
    void malformedRoleClaimsAreIgnored() {
        Jwt jwt = jwt(Map.of("realm_access", Map.of("roles", "admin"), "resource_access", List.of("x")));

        assertThat(converter.convert(jwt)).isEmpty();
    }

    private static Jwt jwt(Map<String, Object> claims) {
        return Jwt.withTokenValue("t")
                .header("alg", "RS256")
                .subject("s")
                .issuedAt(Instant.now())
                .claims(c -> c.putAll(claims))
                .build();
    }
}
