package com.taskmaster.notification.scheduler;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "taskmaster.notifications")
public class NotificationSchedulerProperties {

    private String dueSoonScanCron = "0 */15 * * * *";
    private int dueSoonWindowHours = 24;
}
