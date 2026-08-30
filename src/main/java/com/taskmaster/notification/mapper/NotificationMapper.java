package com.taskmaster.notification.mapper;

import com.taskmaster.notification.domain.Notification;
import com.taskmaster.notification.dto.NotificationResponse;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface NotificationMapper {

    NotificationResponse toResponse(Notification notification);
}
