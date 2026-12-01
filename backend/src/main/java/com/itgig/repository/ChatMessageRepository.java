package com.itgig.repository;

import com.itgig.domain.entity.ChatMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    Page<ChatMessage> findByConversationIdOrderByIdDesc(Long conversationId, Pageable pageable);

    /** before 游标分页（§6.8） */
    @Query("select m from ChatMessage m where m.conversationId = :cid and m.id < :before order by m.id desc")
    Page<ChatMessage> findBefore(@Param("cid") Long conversationId, @Param("before") Long beforeId, Pageable pageable);

    Optional<ChatMessage> findFirstByConversationIdOrderByIdDesc(Long conversationId);

    long countByConversationIdAndIsReadFalseAndSenderIdNot(Long conversationId, Long senderId);

    long countByIsReadFalseAndSenderIdNot(Long senderId);

    @Modifying
    @Query("update ChatMessage m set m.isRead = true where m.conversationId = :cid and m.senderId <> :me")
    int markConversationRead(@Param("cid") Long conversationId, @Param("me") Long meId);
}
