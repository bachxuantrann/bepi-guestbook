package dev.onlybepi.guestbook.revocation;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Tải danh sách chặn và sự kiện tài khoản từ OnlyBepi API (docs/auth-rules.md mục 12 trong repo OnlyBepi).
 *
 * @param enabled tắt thì không tải gì (test tự gọi {@link RevocationPoller#poll()})
 * @param apiUrl địa chỉ OnlyBepi API
 * @param clientId service account của API này, cần client role {@code revocation-read} trên {@code onlybepi-api}
 * @param clientSecret để trống thì không tải được: ghi cảnh báo, API vẫn chạy nhưng không chặn được token bị thu hồi
 * @param pollInterval tải phần thay đổi sau mỗi khoảng này
 * @param deleteDelay nhận {@code user.deleted} thì đợi khoảng này rồi mới xoá lời nhắn (lúc đó mọi token cũ đã bị chặn)
 */
@ConfigurationProperties("guestbook.revocation")
public record RevocationProperties(
        boolean enabled,
        String apiUrl,
        String tokenUrl,
        String clientId,
        String clientSecret,
        Duration pollInterval,
        Duration deleteDelay) {}
