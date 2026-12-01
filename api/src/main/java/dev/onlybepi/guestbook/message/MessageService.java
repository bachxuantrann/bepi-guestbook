package dev.onlybepi.guestbook.message;

import dev.onlybepi.guestbook.common.ApiErrors;
import dev.onlybepi.guestbook.message.MessageDtos.MessagePage;
import dev.onlybepi.guestbook.message.MessageDtos.MessageView;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class MessageService {

    static final int MAX_SIZE = 50;

    private final MessageRepository messages;
    private final Clock clock;

    /**
     * Trang {@code page} (đếm từ 1), mỗi trang {@code size} lời nhắn (1–50).
     * Trang quá số trang hiện có thì trả danh sách rỗng kèm tổng số trang để frontend quay về trang cuối.
     */
    MessagePage page(int page, int size, Viewer viewer) {
        int pageNumber = Math.max(page, 1);
        int pageSize = Math.clamp(size, 1, MAX_SIZE);
        Page<Message> result = messages.findPage(PageRequest.of(pageNumber - 1, pageSize));
        return new MessagePage(
                result.map(m -> MessageView.of(m, viewer)).getContent(),
                pageNumber,
                pageSize,
                result.getTotalElements(),
                result.getTotalPages());
    }

    @Transactional
    MessageView post(Viewer viewer, String content) {
        Message message = Message.create(viewer.sub(), viewer.displayName(), content.strip(), Instant.now(clock));
        return MessageView.of(messages.save(message), viewer);
    }

    /**
     * Xoá lời nhắn. Không phải của mình (và không phải moderator/admin) thì trả 404 như không tồn tại
     * (docs/auth-rules.md mục 5 của OnlyBepi).
     */
    @Transactional
    void delete(long id, Viewer viewer) {
        Message message = messages.findById(id)
                .filter(viewer::canDelete)
                .orElseThrow(() -> ApiErrors.notFound("Không tìm thấy lời nhắn"));
        messages.delete(message);
    }
}
