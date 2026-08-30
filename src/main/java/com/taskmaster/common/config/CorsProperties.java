package com.taskmaster.common.config;

import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "taskmaster.cors")
public class CorsProperties {

    private List<String> allowedOrigins = List.of("http://localhost:3000");
}
