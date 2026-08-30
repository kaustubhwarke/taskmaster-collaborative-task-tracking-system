package com.taskmaster.attachment.mapper;

import com.taskmaster.attachment.domain.Attachment;
import com.taskmaster.attachment.dto.AttachmentResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface AttachmentMapper {

    @Mapping(target = "taskId", source = "task.id")
    @Mapping(target = "uploadedBy", source = "uploadedBy.id")
    AttachmentResponse toResponse(Attachment attachment);
}
