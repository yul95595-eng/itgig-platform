package com.itgig.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/** JPA Auditing：created_at / updated_at 由实体上的 @CreatedDate/@LastModifiedDate 自动维护（SPEC §4 约定）。 */
@Configuration
@EnableJpaAuditing
public class JpaConfig {
}
