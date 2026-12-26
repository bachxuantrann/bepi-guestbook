package dev.onlybepi.guestbook.security;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.onlybepi.guestbook.TestcontainersConfiguration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Bảo mật của Guestbook API qua đúng bộ kiểm tra JWT thật (chữ ký, iss, aud, hạn) với Keycloak giả.
 * Đủ các trường hợp bắt buộc của docs/auth-rules.md mục 14 (OnlyBepi): không token → 401, sai aud → 401,
 * thiếu role → 403, đúng → 200.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SecurityIntegrationTest {

    private static final TestJwtIssuer keycloak = new TestJwtIssuer();
    private static final String NEW_MESSAGE = "{\"content\":\"Xin chào\"}";

    @DynamicPropertySource
    static void issuer(DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", keycloak::issuer);
    }

    @AfterAll
    static void stopIssuer() {
        keycloak.close();
    }

    @Autowired
    MockMvc mvc;

    // --- Công khai ---

    @Test
    void healthNeedsNoToken() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void otherActuatorEndpointsAreNotPublic() throws Exception {
        mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
    }

    // --- 401 ---

    @Test
    void postingWithoutTokenIs401WithProblemDetail() throws Exception {
        mvc.perform(postMessage())
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("Bearer")))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").exists());
    }

    /** Token của project khác (aud = onlybepi-api) không gọi được Guestbook API. */
    @Test
    void tokenForAnotherApiIs401() throws Exception {
        String token = keycloak.builder("alice")
                .realmRoles("user")
                .audience("onlybepi-api")
                .sign();
        mvc.perform(postMessage().with(bearer(token))).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenFromAnotherIssuerIs401() throws Exception {
        String token = keycloak.builder("alice")
                .realmRoles("user")
                .issuer("http://localhost:8180/realms/master")
                .sign();
        mvc.perform(postMessage().with(bearer(token))).andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTokenIs401() throws Exception {
        String token = keycloak.builder("alice")
                .realmRoles("user")
                .expiredAt(Instant.now().minusSeconds(120))
                .sign();
        mvc.perform(postMessage().with(bearer(token))).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenWithWrongSignatureIs401() throws Exception {
        String token = keycloak.builder("alice")
                .realmRoles("user")
                .signedWithForeignKey()
                .sign();
        mvc.perform(postMessage().with(bearer(token))).andExpect(status().isUnauthorized());
    }

    // --- 403 và 200 ---

    @Test
    void userCannotOpenApiDocs() throws Exception {
        mvc.perform(get("/v3/api-docs").with(bearer(keycloak.token("alice", "user"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void adminCanOpenApiDocs() throws Exception {
        mvc.perform(get("/v3/api-docs").with(bearer(keycloak.token("bach", "admin", "user"))))
                .andExpect(status().isOk());
    }

    @Test
    void invitedUserCanReadAndPost() throws Exception {
        String member = keycloak.memberToken("alice");
        mvc.perform(postMessage().with(bearer(member))).andExpect(status().isCreated());
        mvc.perform(get("/api/messages").with(bearer(member))).andExpect(status().isOk());
    }

    /** Đăng nhập được nhưng chưa được mời: không đọc, không viết, không xoá; vẫn hỏi được /api/me. */
    @Test
    void userWithoutInvitationIsForbidden() throws Exception {
        String moderatorOnly = keycloak.builder("mod")
                .realmRoles("user")
                .clientRoles("guestbook-api", "moderator")
                .sign();
        String memberOfAnotherProject = keycloak.builder("eve")
                .realmRoles("user")
                .clientRoles("other-api", "member")
                .sign();
        for (String token : List.of(keycloak.token("eve", "user"), moderatorOnly, memberOfAnotherProject)) {
            mvc.perform(get("/api/messages").with(bearer(token)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403));
            mvc.perform(postMessage().with(bearer(token))).andExpect(status().isForbidden());
            mvc.perform(delete("/api/messages/1").with(bearer(token))).andExpect(status().isForbidden());
            mvc.perform(get("/api/me").with(bearer(token))).andExpect(status().isOk());
        }
    }

    @Test
    void readingWithoutTokenIs401() throws Exception {
        mvc.perform(get("/api/messages")).andExpect(status().isUnauthorized());
    }

    @Test
    void adminNeedsNoInvitation() throws Exception {
        mvc.perform(get("/api/messages").with(bearer(keycloak.token("bach", "admin", "user"))))
                .andExpect(status().isOk());
    }

    /** /api/me đọc client role của chính guestbook-api; role của client khác bị bỏ qua. */
    @Test
    void meReturnsRolesOfThisApiOnly() throws Exception {
        String token = keycloak.builder("mod")
                .realmRoles("user")
                .clientRoles("guestbook-api", "moderator")
                .sign();
        mvc.perform(get("/api/me").with(bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sub").value("mod"))
                .andExpect(jsonPath("$.roles", contains("moderator", "user")));

        String otherClient = keycloak.builder("mod")
                .realmRoles("user")
                .clientRoles("onlybepi-api", "moderator")
                .sign();
        mvc.perform(get("/api/me").with(bearer(otherClient))).andExpect(jsonPath("$.roles", contains("user")));
    }

    // --- CORS ---

    @Test
    void corsAllowsOnlyGuestbookFrontend() throws Exception {
        mvc.perform(options("/api/messages")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5174")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5174"));

        mvc.perform(options("/api/messages")
                        .header(HttpHeaders.ORIGIN, "http://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
    }

    /** Frontend hỏi máy chủ còn chạy không (màn hình "tạm dừng"); chỉ GET, chỉ đúng origin. */
    @Test
    void corsAllowsFrontendToReadHealthOnly() throws Exception {
        mvc.perform(get("/actuator/health").header(HttpHeaders.ORIGIN, "http://localhost:5174"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5174"));

        mvc.perform(get("/actuator/health").header(HttpHeaders.ORIGIN, "http://evil.example"))
                .andExpect(status().isForbidden());

        mvc.perform(options("/actuator/health")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5174")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder postMessage() {
        return post("/api/messages").contentType(MediaType.APPLICATION_JSON).content(NEW_MESSAGE);
    }

    private static RequestPostProcessor bearer(String token) {
        return request -> {
            request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            return request;
        };
    }
}
