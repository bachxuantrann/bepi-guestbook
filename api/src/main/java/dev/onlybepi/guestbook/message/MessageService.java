package dev.onlybepi.guestbook.message;

import dev.onlybepi.guestbook.common.ApiErrors;
import dev.onlybepi.guestbook.message.MessageDtos.MessageView;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class MessageService {

    static final int MAX_LIMIT = 100;

    private final MessageRepository messages;
    private final Clock clock;

    List<MessageView> latest(int limit, Viewer viewer) {
        int size = Math.clamp(limit, 1, MAX_LIMIT);
        return messages.findLatest(PageRequest.of(0, size)).stream()
                .map(m -> MessageView.of(m, viewer))
                .toList();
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
