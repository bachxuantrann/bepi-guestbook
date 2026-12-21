package dev.onlybepi.guestbook.revocation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.onlybepi.guestbook.TestcontainersConfiguration;
import dev.onlybepi.guestbook.security.TestJwtIssuer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Danh sách chặn và sự kiện tài khoản tải từ OnlyBepi (docs/auth-rules.md mục 12, 14 trong repo OnlyBepi).
 * OnlyBepi API và endpoint token của Keycloak được giả bằng một HttpServer.
 */
@SpringBootTest(properties = {"guestbook.revocation.client-secret=test-secret", "guestbook.revocation.delete-delay=1s"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RevocationIntegrationTest {

    private static final TestJwtIssuer keycloak = new TestJwtIssuer();
    private static final HttpServer onlybepi = startOnlyBepi();
    /** Body OnlyBepi trả cho lần gọi /api/internal/revocations tiếp theo. */
    private static final AtomicReference<String> feed = new AtomicReference<>();

    private static final AtomicReference<String> lastAuthorization = new AtomicReference<>();
    private static final AtomicReference<String> lastPathAndQuery = new AtomicReference<>();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", keycloak::issuer);
        String base = "http://127.0.0.1:" + onlybepi.getAddress().getPort();
        registry.add("guestbook.revocation.api-url", () -> base);
        registry.add("guestbook.revocation.token-url", () -> base + "/token");
    }

    @AfterAll
    static void stop() {
        keycloak.close();
        onlybepi.stop(0);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    RevocationPoller poller;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void clean() {
        jdbc.execute("truncate table message restart identity cascade");
    }

    @Test
    void revokedTokensAreRejectedAndDeletedUsersLoseTheirMessages() throws Exception {
        String gone = "user-" + UUID.randomUUID();
        String other = "user-" + UUID.randomUUID();
        String goneToken = keycloak.token(gone, "user");
        String otherToken = keycloak.token(other, "user");
        postMessage(goneToken, "Lời nhắn sẽ bị xoá");
        postMessage(otherToken, "Lời nhắn ở lại");

        Instant now = Instant.now();
        feed.set("""
                {"serverTime":"%1$s",
                 "revocations":[{"sub":"%2$s","revokedAt":"%1$s","expiresAt":"%3$s"}],
                 "events":[{"id":"%4$s","type":"user.deleted","sub":"%2$s","createdAt":"%1$s"}]}
                """.formatted(now, gone, now.plusSeconds(600), UUID.randomUUID()));
        assertThat(poller.poll()).isTrue();
        // Gọi OnlyBepi bằng token của service account
        assertThat(lastAuthorization.get()).isEqualTo("Bearer service-token");

        // Lần tải đầu: không có since
        assertThat(lastPathAndQuery.get()).isEqualTo("/api/internal/revocations");
        mvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + goneToken))
                .andExpect(status().isUnauthorized());

        // Lần sau: chỉ hỏi phần thay đổi, since là query param thật (lùi vài giây so với serverTime lần trước)
        assertThat(poller.poll()).isTrue();
        assertThat(lastPathAndQuery.get()).matches("/api/internal/revocations\\?since=\\d{4}-\\d{2}-\\d{2}T[^&]+Z");
        mvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))
                .andExpect(status().isOk());
        // Token phát sau thời điểm chặn (đăng nhập lại, mở khoá) dùng được
        String newToken = keycloak.builder(gone)
                .realmRoles("user")
                .issuedAt(now.plusSeconds(2))
                .sign();
        mvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + newToken))
                .andExpect(status().isOk());

        // delete-delay = 1s trong test: lời nhắn của người bị xoá biến mất, của người khác còn nguyên
        long deadline = System.currentTimeMillis() + 10_000;
        while (countOf(gone) > 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(200);
        }
        assertThat(countOf(gone)).isZero();
        assertThat(countOf(other)).isEqualTo(1);
    }

    @Test
    void keepsServingWhenOnlyBepiIsDown() throws Exception {
        feed.set(null); // OnlyBepi trả 503
        assertThat(poller.poll()).isFalse();
        String token = keycloak.token("user-" + UUID.randomUUID(), "user");
        mvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    private void postMessage(String token, String content) throws Exception {
        mvc.perform(post("/api/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"" + content + "\"}")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isCreated());
    }

    private int countOf(String owner) {
        return jdbc.queryForObject("select count(*) from message where owner_id = ?", Integer.class, owner);
    }

    private static HttpServer startOnlyBepi() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext(
                    "/token", ex -> reply(ex, 200, "{\"access_token\":\"service-token\",\"expires_in\":300}"));
            server.createContext("/api/internal/revocations", ex -> {
                lastAuthorization.set(ex.getRequestHeaders().getFirst("Authorization"));
                lastPathAndQuery.set(ex.getRequestURI().toString());
                String body = feed.get();
                reply(ex, body == null ? 503 : 200, body == null ? "{}" : body);
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void reply(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
