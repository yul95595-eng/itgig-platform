package com.itgig.dto;

import com.itgig.domain.enums.NotificationType;

import java.time.LocalDateTime;

/** SPEC §6.9 通知 DTO。 */
public final class NotificationDtos {

    private NotificationDtos() {}

    public record NotificationView(
            Long id,
            NotificationType type,
            String typeLabel,
            String title,
            String content,
            String link,
            Boolean readFlag,
            LocalDateTime createdAt) {}
}
