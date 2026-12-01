package dev.onlybepi.guestbook.message;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface MessageRepository extends JpaRepository<Message, Long> {

    /** Lời nhắn mới nhất trước; một câu SQL, không đếm tổng. */
    @Query("select m from Message m order by m.createdAt desc, m.id desc")
    List<Message> findLatest(Pageable pageable);
}
