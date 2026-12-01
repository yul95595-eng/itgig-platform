package com.itgig.repository;

import com.itgig.domain.entity.Conversation;
import com.itgig.domain.enums.ConversationType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    /** 会话唯一元组（§4.12）；服务层负责把 (me, peer) 规范化为 a<b */
    Optional<Conversation> findByConversationTypeAndRefIdAndUserAIdAndUserBId(
            ConversationType type, Long refId, Long userAId, Long userBId);

    @Query("select c from Conversation c where c.userAId = :uid or c.userBId = :uid")
    List<Conversation> findForUser(@Param("uid") Long userId);
}
