package com.minichain.common;

import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Jackson 序列化统一配置。
 * <p>
 * 将 Long / long 统一序列化为字符串，解决雪花 ID（MyBatis-Plus ASSIGN_ID）超过
 * JavaScript Number.MAX_SAFE_INTEGER（2^53-1）后，前端 JSON 解析精度丢失、
 * 导致「按 ID 查询/操作」报「不存在」的问题。
 * <p>
 * 被各服务 {@code @ComponentScan("com.minichain")} 自动扫描生效。
 */
@Configuration
public class JacksonConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer longToStringCustomizer() {
        return builder -> {
            // 仅将包装类型 Long（实体 ID 等雪花 ID）序列化为字符串，
            // 基本类型 long（如分页 total、数量等）保持数字，避免前端分页/统计异常。
            builder.serializerByType(Long.class, ToStringSerializer.instance);
        };
    }
}
