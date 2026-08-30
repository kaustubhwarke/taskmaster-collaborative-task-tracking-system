package com.taskmaster.security;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "taskmaster.security.jwt")
public class JwtProperties {

    private String secret;
    private long accessTokenTtlMinutes = 15;
    private long refreshTokenTtlDays = 30;
    private String issuer = "taskmaster-api";
}
