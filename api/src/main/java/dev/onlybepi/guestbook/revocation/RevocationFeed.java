package dev.onlybepi.guestbook.revocation;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Response của {@code GET /api/internal/revocations} trên OnlyBepi API. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RevocationFeed(Instant serverTime, List<Revocation> revocations, List<Event> events) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Revocation(String sub, Instant revokedAt, Instant expiresAt) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Event(UUID id, String type, String sub, Instant createdAt) {}
}
