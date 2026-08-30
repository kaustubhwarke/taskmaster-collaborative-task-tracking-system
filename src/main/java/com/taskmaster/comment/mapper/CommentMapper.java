package com.taskmaster.comment.mapper;

import com.taskmaster.comment.domain.Comment;
import com.taskmaster.comment.dto.CommentResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface CommentMapper {

    @Mapping(target = "taskId", source = "task.id")
    @Mapping(target = "authorId", source = "author.id")
    @Mapping(target = "authorName", source = "author.fullName")
    CommentResponse toResponse(Comment comment);
}
