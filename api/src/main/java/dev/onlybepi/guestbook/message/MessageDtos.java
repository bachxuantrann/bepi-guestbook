package dev.onlybepi.guestbook.message;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import lombok.experimental.UtilityClass;

@UtilityClass
class MessageDtos {

    record NewMessage(
            @NotBlank(message = "Lời nhắn không được để trống") @Size(max = 500, message = "Lời nhắn tối đa 500 ký tự")
            String content) {}

    /**
     * Lời nhắn trả ra ngoài. Không trả {@code owner_id}, chỉ cho biết lời nhắn có phải của người đang xem không.
     *
     * @param mine lời nhắn của người đang xem
     * @param canDelete người đang xem xoá được (chủ lời nhắn, moderator hoặc admin)
     */
    record MessageView(Long id, String authorName, String content, Instant createdAt, boolean mine, boolean canDelete) {

        static MessageView of(Message message, Viewer viewer) {
            boolean mine = viewer != null && viewer.sub().equals(message.getOwnerId());
            boolean canDelete = viewer != null && viewer.canDelete(message);
            return new MessageView(
                    message.getId(),
                    message.getAuthorName(),
                    message.getContent(),
                    message.getCreatedAt(),
                    mine,
                    canDelete);
        }
    }
}
