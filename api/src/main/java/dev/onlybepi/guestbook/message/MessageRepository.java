package dev.onlybepi.guestbook.message;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface MessageRepository extends JpaRepository<Message, Long> {

    /** Một trang lời nhắn, mới nhất trước: một câu lấy dữ liệu + một câu đếm tổng. */
    @Query(
            value = "select m from Message m order by m.createdAt desc, m.id desc",
            countQuery = "select count(m) from Message m")
    Page<Message> findPage(Pageable pageable);
}
