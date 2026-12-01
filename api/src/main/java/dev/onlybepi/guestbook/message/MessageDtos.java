package dev.onlybepi.guestbook.message;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import lombok.experimental.UtilityClass;

@UtilityClass
class MessageDtos {

    record NewMessage(
            @NotBlank(message = "Lời nhắn không được để trống") @Size(max = 500, message = "Lời nhắn tối đa 500 ký tự")
            String content) {}

    /**
     * Một trang lời nhắn.
     *
     * @param page trang hiện tại, đếm từ 1
     * @param size số lời nhắn mỗi trang
     * @param totalItems tổng số lời nhắn
     * @param totalPages tổng số trang (0 khi chưa có lời nhắn nào)
     */
    record MessagePage(List<MessageView> items, int page, int size, long totalItems, int totalPages) {}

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
