package dev.onlybepi.guestbook.security;

import dev.onlybepi.guestbook.revocation.RevocationList;
import dev.onlybepi.guestbook.revocation.RevokedSubjectFilter;
import jakarta.validation.constraints.NotBlank;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.validation.annotation.Validated;
import tools.jackson.databind.json.JsonMapper;

/**
 * Guestbook API là OAuth2 resource server (bản copy từ OnlyBepi API, sau này gom vào Bepi SDK): chỉ kiểm tra Bearer JWT do Keycloak (realm onlybepi) phát.
 * {@code iss} và {@code aud} (= {@code guestbook.security.api-client-id}) do Spring kiểm tra theo cấu hình
 * {@code spring.security.oauth2.resourceserver.jwt.*}. Quy tắc: docs/auth-rules.md mục 5 trong repo OnlyBepi.
 */
@Configuration
@RequiredArgsConstructor
public class SecurityConfig {

    private final SecurityProperties properties;

    @Bean
    KeycloakRoleConverter keycloakRoleConverter() {
        return new KeycloakRoleConverter(properties.apiClientId());
    }

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, KeycloakRoleConverter roles, RevocationList revocations)
            throws Exception {
        JwtAuthenticationConverter jwtConverter = new JwtAuthenticationConverter();
        jwtConverter.setJwtGrantedAuthoritiesConverter(roles);

        http.csrf(AbstractHttpConfigurer::disable) // không dùng cookie nên không cần CSRF
                .cors(Customizer.withDefaults()) // lấy cấu hình CORS của WebConfig
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        // Công khai: khai báo rõ từng cái
                        .requestMatchers("/actuator/health", "/actuator/health/**")
                        .permitAll()
                        .requestMatchers("/error")
                        .permitAll()
                        // Chỉ admin
                        .requestMatchers("/actuator/**", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**")
                        .hasRole("admin")
                        // Mọi tài khoản: frontend cần biết người này đã được mời chưa
                        .requestMatchers("/api/me")
                        .authenticated()
                        // Còn lại: chỉ người được mời (client role member, admin OnlyBepi gán trong Console)
                        .anyRequest()
                        .hasAnyRole("member", "admin"))
                .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(jwtConverter))
                        .authenticationEntryPoint(problemEntryPoint())
                        .accessDeniedHandler(problemAccessDenied()))
                .exceptionHandling(
                        e -> e.authenticationEntryPoint(problemEntryPoint()).accessDeniedHandler(problemAccessDenied()))
                // Người bị khoá, xoá, đăng xuất mọi thiết bị ở OnlyBepi: token cũ bị 401 trong khoảng 10 giây
                .addFilterAfter(
                        new RevokedSubjectFilter(revocations, problemEntryPoint()),
                        BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    /** 401 dạng ProblemDetail, vẫn giữ header WWW-Authenticate chuẩn của Bearer. */
    private static AuthenticationEntryPoint problemEntryPoint() {
        BearerTokenAuthenticationEntryPoint bearer = new BearerTokenAuthenticationEntryPoint();
        return (request, response, ex) -> {
            bearer.commence(request, response, ex);
            writeProblem(response, HttpStatus.UNAUTHORIZED, "Cần đăng nhập hoặc token không hợp lệ");
        };
    }

    /** 403 dạng ProblemDetail: đúng người nhưng thiếu role, frontend hiện "Bạn không có quyền". */
    private static AccessDeniedHandler problemAccessDenied() {
        BearerTokenAccessDeniedHandler bearer = new BearerTokenAccessDeniedHandler();
        return (request, response, ex) -> {
            bearer.handle(request, response, ex);
            writeProblem(
                    response,
                    HttpStatus.FORBIDDEN,
                    "Bạn không có quyền làm việc này, hoặc chưa được mời vào Guestbook");
        };
    }

    private static void writeProblem(
            jakarta.servlet.http.HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(JsonMapper.shared().writeValueAsString(problem));
    }

    /**
     * @param apiClientId client Keycloak đại diện cho API này: là audience, và là nơi chứa client role.
     *     Chỉ khai báo ở application.yml, không có giá trị mặc định: thiếu thì app dừng ngay lúc khởi động.
     */
    @Validated
    @ConfigurationProperties("guestbook.security")
    public record SecurityProperties(@NotBlank String apiClientId) {}
}
