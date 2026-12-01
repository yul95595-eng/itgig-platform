package com.itgig.domain.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

/** SPEC §4.15 platform_settings（键值配置，种子见 §4.15 / §8）。 */
@Entity
@Table(name = "platform_settings", uniqueConstraints =
        @UniqueConstraint(name = "uq_settings_key", columnNames = "config_key"))
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class PlatformSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "config_key", nullable = false, length = 60)
    private String configKey;

    @Column(name = "config_value", nullable = false, length = 255)
    private String configValue;

    @Column(length = 255)
    private String description;

    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
