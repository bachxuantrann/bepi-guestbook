package dev.onlybepi.guestbook.message;

import dev.onlybepi.guestbook.message.MessageDtos.MessageView;
import dev.onlybepi.guestbook.message.MessageDtos.NewMessage;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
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

    /** Công khai. Gửi kèm token (không bắt buộc) thì biết lời nhắn nào của mình, nào xoá được. */
    @GetMapping("/api/public/messages")
    List<MessageView> list(@RequestParam(defaultValue = "50") int limit, Authentication authentication) {
        return service.latest(limit, Viewer.from(authentication));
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
