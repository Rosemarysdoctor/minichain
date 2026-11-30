package com.minichain.user.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * JWT 配置（从 application.yml / 环境变量读取）
 * <p>
 * 密钥通过环境变量 MINICHAIN_JWT_SECRET 注入，本地开发才使用默认占位值；
 * 生产环境强制要求覆盖（长度 >= 32 字节），避免硬编码泄露。
 */
@Configuration
@ConfigurationProperties(prefix = "minichain.jwt")
public class JwtConfig {

    /** HS256 签名密钥（长度需 >= 32 字节） */
    private String secret;

    /** token 有效期（小时） */
    private int expireHours = 24;

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public int getExpireHours() {
        return expireHours;
    }

    public void setExpireHours(int expireHours) {
        this.expireHours = expireHours;
    }
}
