package dev.onlybepi.guestbook.message;

import dev.onlybepi.guestbook.message.MessageDtos.MessagePage;
import dev.onlybepi.guestbook.message.MessageDtos.MessageView;
import dev.onlybepi.guestbook.message.MessageDtos.NewMessage;
import jakarta.validation.Valid;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class MessageController {

    private final MessageService service;

    /**
     * Công khai, phân trang ({@code page} đếm từ 1, {@code size} 1–50). Gửi kèm token (không bắt buộc) thì
     * biết lời nhắn nào của mình, nào xoá được.
     */
    @GetMapping("/api/public/messages")
    MessagePage list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication authentication) {
        return service.page(page, size, Viewer.from(authentication));
    }

    @PostMapping("/api/messages")
    ResponseEntity<MessageView> post(@Valid @RequestBody NewMessage body, Authentication authentication) {
        MessageView created = service.post(Viewer.from(authentication), body.content());
        return ResponseEntity.created(URI.create("/api/messages/" + created.id()))
                .body(created);
    }

    @DeleteMapping("/api/messages/{id}")
    ResponseEntity<Void> delete(@PathVariable long id, Authentication authentication) {
        service.delete(id, Viewer.from(authentication));
        return ResponseEntity.noContent().build();
    }
}
