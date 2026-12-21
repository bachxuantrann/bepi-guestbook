package dev.onlybepi.guestbook.message;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Xoá dữ liệu của người đã xoá tài khoản ở OnlyBepi. Chạy lại nhiều lần không sao. */
@Slf4j
@Component
@RequiredArgsConstructor
public class MessageCleanup {

    private final MessageRepository repository;

    @Transactional
    public int deleteAllOf(String ownerId) {
        int deleted = repository.deleteByOwner(ownerId);
        log.info("Đã xoá {} lời nhắn của tài khoản {} (user.deleted)", deleted, ownerId);
        return deleted;
    }
}
