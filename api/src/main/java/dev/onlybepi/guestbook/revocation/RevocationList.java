package dev.onlybepi.guestbook.revocation;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** Danh sách chặn trong bộ nhớ: {@code sub} → thời điểm chặn, hết hạn thì tự bỏ. */
@Component
public class RevocationList {

    private record Entry(Instant revokedAt, Instant expiresAt) {}

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    /** Token phát trước thời điểm chặn thì bị từ chối. */
    public boolean isRevoked(String sub, Instant issuedAt) {
        Entry entry = entries.get(sub);
        if (entry == null || !Instant.now().isBefore(entry.expiresAt())) {
            return false;
        }
        return issuedAt == null || issuedAt.isBefore(entry.revokedAt());
    }

    void put(RevocationFeed.Revocation r) {
        entries.merge(
                r.sub(),
                new Entry(r.revokedAt(), r.expiresAt()),
                (a, b) -> a.revokedAt().isAfter(b.revokedAt()) ? a : b);
    }

    void dropExpired() {
        Instant now = Instant.now();
        entries.values().removeIf(e -> !now.isBefore(e.expiresAt()));
    }

    int size() {
        return entries.size();
    }
}
