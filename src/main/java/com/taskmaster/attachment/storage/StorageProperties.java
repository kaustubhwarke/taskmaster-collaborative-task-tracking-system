package com.taskmaster.attachment.storage;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "taskmaster.storage")
public class StorageProperties {

    private String strategy = "local";
    private Local local = new Local();
    private long maxFileSizeBytes = 20_971_520L;

    @Getter
    @Setter
    public static class Local {
        private String basePath = "./uploads";
    }
}
