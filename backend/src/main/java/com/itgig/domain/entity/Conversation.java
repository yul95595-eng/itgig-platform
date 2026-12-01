package com.itgig.domain.entity;

import com.itgig.domain.enums.ConversationType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

/**
 * SPEC §4.12 conversations。
 * 唯一 (conversation_type, ref_id, user_a_id, user_b_id)；
 * 创建会话时约定 user_a_id < user_b_id（规范化），保证双向只有一条会话。
 */
@Entity
@Table(name = "conversations", uniqueConstraints =
        @UniqueConstraint(name = "uq_conversations_tuple", columnNames = {"conversation_type", "ref_id", "user_a_id", "user_b_id"}))
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "conversation_type", nullable = false, length = 20)
    private ConversationType conversationType;

    @Column(name = "ref_id", nullable = false)
    private Long refId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_a_id")
    private User userA;

    @Column(name = "user_a_id", insertable = false, updatable = false)
    private Long userAId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_b_id")
    private User userB;

    @Column(name = "user_b_id", insertable = false, updatable = false)
    private Long userBId;

    @Column(name = "last_message_id")
    private Long lastMessageId;

    @Column(name = "last_message_at")
    private LocalDateTime lastMessageAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // 派生只读列镜像赋值：新建会话后同事务内 peerOf() 读取 userAId/userBId，
    // 不镜像会在打开会话时 NPE。
    public void setUserA(User userA) {
        this.userA = userA;
        this.userAId = userA == null ? null : userA.getId();
    }

    public void setUserB(User userB) {
        this.userB = userB;
        this.userBId = userB == null ? null : userB.getId();
    }
}
