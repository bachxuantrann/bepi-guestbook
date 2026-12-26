package dev.onlybepi.guestbook.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.onlybepi.guestbook.TestcontainersConfiguration;
import dev.onlybepi.guestbook.security.TestJwtIssuer;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MessageApiIntegrationTest {

    private static final TestJwtIssuer keycloak = new TestJwtIssuer();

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

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManagerFactory entityManagerFactory;

    private final String alice = keycloak.memberToken("alice");
    private final String bob = keycloak.memberToken("bob");

    @AfterEach
    void cleanDatabase() {
        jdbc.execute("truncate table message restart identity cascade");
    }

    @Test
    void postedMessageAppearsFirstWithAuthorFromToken() throws Exception {
        postAs(alice, "Lời nhắn thứ nhất").andExpect(status().isCreated());
        postAs(bob, "  Chào OnlyBepi  ")
                .andExpect(status().isCreated())
                .andExpect(header().exists(HttpHeaders.LOCATION))
                .andExpect(jsonPath("$.content").value("Chào OnlyBepi"))
                .andExpect(jsonPath("$.authorName").value("Test bob"))
                .andExpect(jsonPath("$.mine").value(true));

        mvc.perform(get("/api/messages").with(bearer(bob)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].content").value("Chào OnlyBepi"))
                .andExpect(jsonPath("$.items[1].content").value("Lời nhắn thứ nhất"))
                // Không lộ owner_id ra ngoài
                .andExpect(jsonPath("$.items[0].ownerId").doesNotExist());
    }

    @Test
    void listMarksOwnMessagesForTheViewer() throws Exception {
        postAs(alice, "Của Alice");

        mvc.perform(get("/api/messages").with(bearer(bob)))
                .andExpect(jsonPath("$.items[0].mine").value(false))
                .andExpect(jsonPath("$.items[0].canDelete").value(false));
        mvc.perform(get("/api/messages").with(bearer(alice)))
                .andExpect(jsonPath("$.items[0].mine").value(true))
                .andExpect(jsonPath("$.items[0].canDelete").value(true));
        mvc.perform(get("/api/messages").with(bearer(bob)))
                .andExpect(jsonPath("$.items[0].mine").value(false))
                .andExpect(jsonPath("$.items[0].canDelete").value(false));
    }

    @Test
    void ownerCanDeleteOwnMessage() throws Exception {
        long id = idOf(postAs(alice, "Sẽ xoá"));

        mvc.perform(delete("/api/messages/{id}", id).with(bearer(alice))).andExpect(status().isNoContent());
        mvc.perform(get("/api/messages").with(bearer(bob)))
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    /** Lời nhắn của người khác: trả 404 như không tồn tại và không bị xoá (auth-rules mục 5). */
    @Test
    void userCannotDeleteSomeoneElsesMessage() throws Exception {
        long id = idOf(postAs(alice, "Của Alice"));

        mvc.perform(delete("/api/messages/{id}", id).with(bearer(bob)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
        mvc.perform(get("/api/messages").with(bearer(bob)))
                .andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test
    void moderatorClientRoleCanDeleteAnyMessage() throws Exception {
        long id = idOf(postAs(alice, "Spam"));
        String moderator = keycloak.builder("mod")
                .realmRoles("user")
                .clientRoles("guestbook-api", "member", "moderator")
                .sign();

        mvc.perform(get("/api/messages").with(bearer(moderator)))
                .andExpect(jsonPath("$.items[0].canDelete").value(true));
        mvc.perform(delete("/api/messages/{id}", id).with(bearer(moderator))).andExpect(status().isNoContent());
    }

    @Test
    void realmAdminCanDeleteAnyMessage() throws Exception {
        long id = idOf(postAs(alice, "Spam"));

        mvc.perform(delete("/api/messages/{id}", id).with(bearer(keycloak.token("bach", "admin", "user"))))
                .andExpect(status().isNoContent());
    }

    /** Role moderator của project khác không có tác dụng ở Guestbook. */
    @Test
    void moderatorRoleOfAnotherClientDoesNotCount() throws Exception {
        long id = idOf(postAs(alice, "Của Alice"));
        String token = keycloak.builder("mod")
                .realmRoles("user")
                .clientRoles("guestbook-api", "member")
                .clientRoles("onlybepi-api", "moderator")
                .sign();

        mvc.perform(delete("/api/messages/{id}", id).with(bearer(token))).andExpect(status().isNotFound());
    }

    @Test
    void deletingUnknownMessageIs404() throws Exception {
        mvc.perform(delete("/api/messages/999").with(bearer(alice))).andExpect(status().isNotFound());
    }

    @Test
    void blankOrTooLongContentIsRejected() throws Exception {
        postAs(alice, "   ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.content").exists());
        postAs(alice, "a".repeat(501))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.content").exists());
    }

    @Test
    void messagesArePagedNewestFirst() throws Exception {
        for (int i = 1; i <= 12; i++) {
            postAs(alice, "Tin " + i);
        }

        mvc.perform(get("/api/messages?page=1&size=5").with(bearer(bob)))
                .andExpect(jsonPath("$.items.length()").value(5))
                .andExpect(jsonPath("$.items[0].content").value("Tin 12"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalItems").value(12))
                .andExpect(jsonPath("$.totalPages").value(3));
        mvc.perform(get("/api/messages?page=3&size=5").with(bearer(bob)))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[1].content").value("Tin 1"));
        // Trang vượt quá: danh sách rỗng, vẫn có tổng số trang để frontend quay về trang cuối
        mvc.perform(get("/api/messages?page=9&size=5").with(bearer(bob)))
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.totalPages").value(3));
    }

    @Test
    void pageAndSizeAreClamped() throws Exception {
        for (int i = 0; i < 3; i++) {
            postAs(alice, "Tin " + i);
        }
        // Mặc định 10 mỗi trang, trang 1
        mvc.perform(get("/api/messages").with(bearer(bob)))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(10));
        mvc.perform(get("/api/messages?page=0&size=0").with(bearer(bob)))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.items.length()").value(1));
        mvc.perform(get("/api/messages?size=1000").with(bearer(bob)))
                .andExpect(jsonPath("$.size").value(50));
    }

    @Test
    void emptyGuestbookHasNoPages() throws Exception {
        mvc.perform(get("/api/messages").with(bearer(bob)))
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.totalItems").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));
    }

    /** Chống N+1: một trang chỉ tốn một câu lấy dữ liệu + một câu đếm, không tăng theo số lời nhắn. */
    @Test
    void listingDoesNotCauseNPlusOneQueries() throws Exception {
        for (int i = 0; i < 8; i++) {
            postAs(i % 2 == 0 ? alice : bob, "Tin " + i);
        }
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();

        stats.clear();
        mvc.perform(get("/api/messages?size=5").with(bearer(alice)))
                .andExpect(jsonPath("$.items.length()").value(5));
        assertThat(stats.getPrepareStatementCount()).isEqualTo(2);
    }

    private ResultActions postAs(String token, String content) throws Exception {
        String body = JsonMapper.shared().writeValueAsString(new MessageDtos.NewMessage(content));
        return mvc.perform(post("/api/messages")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .with(bearer(token)));
    }

    private static long idOf(ResultActions created) throws Exception {
        String json = created.andReturn().getResponse().getContentAsString();
        return JsonMapper.shared().readTree(json).get("id").asLong();
    }

    private static RequestPostProcessor bearer(String token) {
        return request -> {
            request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            return request;
        };
    }
}
