package dev.onlybepi.guestbook.message;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Một lời nhắn trong lưu bút. Không sửa được sau khi gửi (chỉ xoá), nên không cần {@code @Version}.
 * Người viết gắn qua {@code owner_id} = claim {@code sub}; không có bảng users.
 */
@Entity
@Table(name = "message")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_id", nullable = false, updatable = false, length = 64)
    private String ownerId;

    /** Tên hiển thị lúc gửi (name hoặc preferred_username trong token), chỉ để hiện, không dùng làm khoá. */
    @Column(name = "author_name", nullable = false, updatable = false, length = 100)
    private String authorName;

    @Column(nullable = false, updatable = false, length = 500)
    private String content;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    static Message create(String ownerId, String authorName, String content, Instant now) {
        Message message = new Message();
        message.ownerId = ownerId;
        message.authorName = authorName;
        message.content = content;
        message.createdAt = now;
        return message;
    }
}
