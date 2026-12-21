package dev.onlybepi.guestbook.revocation;

import dev.onlybepi.guestbook.message.MessageCleanup;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Cứ {@code poll-interval} tải phần thay đổi của danh sách chặn và sự kiện tài khoản từ OnlyBepi API.
 *
 * <ul>
 *   <li>OnlyBepi API không trả lời: giữ danh sách cũ, ghi cảnh báo, API vẫn phục vụ (không chặn tất cả).
 *   <li>{@code user.deleted}: hẹn giờ xoá lời nhắn của người đó sau {@code delete-delay}. Xoá chạy lại nhiều lần
 *       không sao, nên nhận trùng sự kiện (lần tải đầu sau khi khởi động lại) cũng không hỏng gì.
 * </ul>
 */
@Slf4j
@Component
public class RevocationPoller {

    /** Lùi {@code since} lại một chút để không sót dòng OnlyBepi ghi đúng lúc đang trả lời lần tải trước. */
    private static final Duration OVERLAP = Duration.ofSeconds(5);
    /** Nhớ id sự kiện đã xử lý lâu hơn khoảng OnlyBepi gửi lại khi tải lần đầu (24 giờ). */
    private static final Duration REMEMBER_EVENTS = Duration.ofHours(25);

    private final OnlyBepiRevocationClient client;
    private final RevocationList list;
    private final MessageCleanup cleanup;
    private final TaskScheduler scheduler;
    private final RevocationProperties properties;
    private final Map<UUID, Instant> handledEvents = new ConcurrentHashMap<>();
    private Instant lastServerTime;
    private boolean warnedNotConfigured;

    RevocationPoller(
            OnlyBepiRevocationClient client,
            RevocationList list,
            MessageCleanup cleanup,
            TaskScheduler scheduler,
            RevocationProperties properties) {
        this.client = client;
        this.list = list;
        this.cleanup = cleanup;
        this.scheduler = scheduler;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${guestbook.revocation.poll-interval}")
    void scheduledPoll() {
        poll();
    }

    /** Tải một lần; trả false nếu không tải được. */
    public synchronized boolean poll() {
        if (!client.configured()) {
            if (!warnedNotConfigured) {
                log.warn(
                        "Chưa cấu hình guestbook.revocation.client-secret: không tải được danh sách chặn của OnlyBepi");
                warnedNotConfigured = true;
            }
            return false;
        }
        RevocationFeed feed;
        try {
            feed = client.fetch(lastServerTime == null ? null : lastServerTime.minus(OVERLAP));
        } catch (RuntimeException e) {
            log.warn("Không tải được danh sách chặn từ OnlyBepi API, dùng tạm danh sách cũ: {}", e.getMessage());
            return false;
        }
        if (feed == null) {
            return false;
        }
        feed.revocations().forEach(list::put);
        list.dropExpired();
        feed.events().forEach(this::handle);
        handledEvents.values().removeIf(at -> at.isBefore(Instant.now().minus(REMEMBER_EVENTS)));
        lastServerTime = feed.serverTime();
        return true;
    }

    private void handle(RevocationFeed.Event event) {
        if (handledEvents.putIfAbsent(event.id(), event.createdAt()) != null) {
            return;
        }
        if ("user.deleted".equals(event.type())) {
            Instant at = event.createdAt().plus(properties.deleteDelay());
            log.info("Tài khoản {} đã bị xoá ở OnlyBepi: hẹn xoá lời nhắn lúc {}", event.sub(), at);
            scheduler.schedule(() -> cleanup.deleteAllOf(event.sub()), at);
        }
    }

    @Configuration
    @EnableScheduling
    @ConditionalOnBooleanProperty("guestbook.revocation.enabled")
    static class Scheduling {}

    /** Luồng hẹn giờ xoá lời nhắn và chạy lịch tải; có sẵn cả khi tắt lịch (test). */
    @Configuration
    static class Scheduler {
        @org.springframework.context.annotation.Bean
        org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler taskScheduler() {
            var scheduler = new org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler();
            scheduler.setPoolSize(2);
            scheduler.setThreadNamePrefix("revocation-");
            return scheduler;
        }
    }
}
