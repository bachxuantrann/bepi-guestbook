package dev.onlybepi.guestbook.revocation;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

/** Gọi OnlyBepi API bằng token client credentials của service account {@code guestbook-api}. */
@Component
class OnlyBepiRevocationClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final RevocationProperties properties;
    private final RestClient client;
    private String token;
    private Instant tokenExpiresAt = Instant.EPOCH;

    OnlyBepiRevocationClient(RevocationProperties properties) {
        this.properties = properties;
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(TIMEOUT)
                .build());
        factory.setReadTimeout(TIMEOUT);
        this.client = RestClient.builder().requestFactory(factory).build();
    }

    boolean configured() {
        return properties.clientSecret() != null && !properties.clientSecret().isBlank();
    }

    /** {@code since} null là lần tải đầu: toàn bộ danh sách còn hiệu lực. */
    RevocationFeed fetch(Instant since) {
        try {
            return get(since);
        } catch (HttpClientErrorException.Unauthorized e) {
            // Token của service account hết hạn sớm (Keycloak khởi động lại...): xin token mới, thử một lần nữa
            token = null;
            return get(since);
        }
    }

    private RevocationFeed get(Instant since) {
        return client.get()
                .uri(UriComponentsBuilder.fromUriString(properties.apiUrl())
                        .path("/api/internal/revocations")
                        .queryParamIfPresent("since", java.util.Optional.ofNullable(since))
                        .build()
                        .toUri())
                .headers(h -> h.setBearerAuth(token()))
                .retrieve()
                .body(RevocationFeed.class);
    }

    private synchronized String token() {
        if (token != null && Instant.now().isBefore(tokenExpiresAt)) {
            return token;
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        TokenResponse response = client.post()
                .uri(properties.tokenUrl())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(TokenResponse.class);
        if (response == null || response.accessToken() == null) {
            throw new IllegalStateException("Keycloak không trả token cho " + properties.clientId());
        }
        token = response.accessToken();
        tokenExpiresAt = Instant.now().plusSeconds(Math.max(response.expiresIn() - 30, 10));
        return token;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TokenResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("expires_in") long expiresIn) {}
}
