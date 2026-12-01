package com.itgig.config;

import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.TimeZone;

/**
 * Jackson 全局约定（SPEC §6.1 / §4）：
 * - LocalDateTime → yyyy-MM-dd HH:mm:ss；LocalDate → yyyy-MM-dd；
 * - 时区 GMT+8；
 * - BigDecimal 金额序列化为字符串数字，避免前端 double 精度损失。
 */
@Configuration
public class JacksonConfig {

    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";
    public static final String DATE_PATTERN = "yyyy-MM-dd";

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer itgigJacksonCustomizer() {
        return builder -> {
            JavaTimeModule module = new JavaTimeModule();
            module.addSerializer(LocalDateTime.class,
                    new LocalDateTimeSerializer(java.time.format.DateTimeFormatter.ofPattern(DATE_TIME_PATTERN)));
            module.addDeserializer(LocalDateTime.class,
                    new LocalDateTimeDeserializer(java.time.format.DateTimeFormatter.ofPattern(DATE_TIME_PATTERN)));
            module.addSerializer(LocalDate.class,
                    new LocalDateSerializer(java.time.format.DateTimeFormatter.ofPattern(DATE_PATTERN)));
            module.addDeserializer(LocalDate.class,
                    new LocalDateDeserializer(java.time.format.DateTimeFormatter.ofPattern(DATE_PATTERN)));
            builder.modules(module);
            builder.featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
            builder.serializerByType(BigDecimal.class, ToStringSerializer.instance);
            builder.timeZone(TimeZone.getTimeZone(ZoneId.of("GMT+8")));
        };
    }
}
