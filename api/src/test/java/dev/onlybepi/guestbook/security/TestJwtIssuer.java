package dev.onlybepi.guestbook.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keycloak giả cho test: phục vụ discovery và JWKS như realm thật, và ký token bằng khoá RSA sinh lúc chạy.
 * Nhờ vậy test đi qua đúng bộ kiểm tra JWT của Spring (chữ ký, iss, aud, hạn) thay vì giả lập authentication.
 */
public final class TestJwtIssuer implements AutoCloseable {

    public static final String AUDIENCE = "guestbook-api";

    private final HttpServer server;
    private final RSAKey key;
    /** Khoá khác, dùng để tạo token sai chữ ký. */
    private final RSAKey foreignKey;

    public TestJwtIssuer() {
        try {
            key = new RSAKeyGenerator(2048).keyID("test-key").generate();
            foreignKey = new RSAKeyGenerator(2048).keyID("test-key").generate();
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext(
                "/realms/onlybepi/.well-known/openid-configuration", ex -> json(ex, """
                {"issuer":"%1$s","jwks_uri":"%1$s/protocol/openid-connect/certs",
                 "authorization_endpoint":"%1$s/protocol/openid-connect/auth",
                 "token_endpoint":"%1$s/protocol/openid-connect/token",
                 "subject_types_supported":["public"],"response_types_supported":["code"],
                 "id_token_signing_alg_values_supported":["RS256"]}
                """.formatted(issuer())));
        server.createContext(
                "/realms/onlybepi/protocol/openid-connect/certs",
                ex -> json(ex, new JWKSet(key.toPublicJWK()).toString()));
        server.start();
    }

    public String issuer() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/realms/onlybepi";
    }

    /** Token hợp lệ của người dùng có các realm role cho trước. */
    public String token(String sub, String... realmRoles) {
        return builder(sub).realmRoles(realmRoles).sign();
    }

    /** Người đã được mời vào Guestbook. */
    public String memberToken(String sub) {
        return builder(sub).realmRoles("user").clientRoles(AUDIENCE, "member").sign();
    }

    public TokenBuilder builder(String sub) {
        return new TokenBuilder(sub);
    }

    @Override
    public void close() {
        server.stop(0);
    }

    public final class TokenBuilder {
        private final JWTClaimsSet.Builder claims;
        private boolean foreignSignature;

        private TokenBuilder(String sub) {
            Instant now = Instant.now();
            claims = new JWTClaimsSet.Builder()
                    .jwtID(UUID.randomUUID().toString())
                    .issuer(TestJwtIssuer.this.issuer())
                    .subject(sub)
                    .audience(AUDIENCE)
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plus(Duration.ofMinutes(5))))
                    .claim("preferred_username", "user-" + sub)
                    .claim("email", sub + "@example.test")
                    .claim("name", "Test " + sub);
        }

        /** Gọi nhiều lần để có role ở nhiều client. */
        private final Map<String, Object> resourceAccess = new HashMap<>();

        public TokenBuilder realmRoles(String... roles) {
            claims.claim("realm_access", Map.of("roles", List.of(roles)));
            return this;
        }

        public TokenBuilder clientRoles(String client, String... roles) {
            resourceAccess.put(client, Map.of("roles", List.of(roles)));
            claims.claim("resource_access", resourceAccess);
            return this;
        }

        public TokenBuilder audience(String... audience) {
            claims.audience(List.of(audience));
            return this;
        }

        public TokenBuilder issuer(String issuer) {
            claims.issuer(issuer);
            return this;
        }

        public TokenBuilder expiredAt(Instant expiry) {
            claims.issueTime(Date.from(expiry.minus(Duration.ofMinutes(5)))).expirationTime(Date.from(expiry));
            return this;
        }

        /** Thời điểm phát token (iat), để thử danh sách chặn. */
        public TokenBuilder issuedAt(Instant issuedAt) {
            claims.issueTime(Date.from(issuedAt)).expirationTime(Date.from(issuedAt.plus(Duration.ofMinutes(5))));
            return this;
        }

        public TokenBuilder signedWithForeignKey() {
            foreignSignature = true;
            return this;
        }

        public String sign() {
            try {
                RSAKey signingKey = foreignSignature ? foreignKey : key;
                SignedJWT jwt = new SignedJWT(
                        new JWSHeader.Builder(JWSAlgorithm.RS256)
                                .keyID(signingKey.getKeyID())
                                .build(),
                        claims.build());
                jwt.sign(new RSASSASigner(signingKey));
                return jwt.serialize();
            } catch (JOSEException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private static void json(HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
