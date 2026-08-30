package com.taskmaster.comment.service;

import com.taskmaster.comment.domain.Comment;
import com.taskmaster.comment.dto.CommentResponse;
import com.taskmaster.comment.dto.CreateCommentRequest;
import com.taskmaster.comment.dto.UpdateCommentRequest;
import com.taskmaster.comment.mapper.CommentMapper;
import com.taskmaster.comment.repository.CommentRepository;
import com.taskmaster.common.exception.ForbiddenOperationException;
import com.taskmaster.common.exception.ResourceNotFoundException;
import com.taskmaster.common.web.PageResponse;
import com.taskmaster.event.CommentAddedEvent;
import com.taskmaster.security.TeamSecurity;
import com.taskmaster.task.domain.Task;
import com.taskmaster.task.repository.TaskRepository;
import com.taskmaster.team.domain.TeamRole;
import com.taskmaster.user.domain.User;
import com.taskmaster.user.repository.UserRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class CommentService {

    private final CommentRepository commentRepository;
    private final TaskRepository taskRepository;
    private final UserRepository userRepository;
    private final CommentMapper commentMapper;
    private final TeamSecurity teamSecurity;
    private final ApplicationEventPublisher eventPublisher;

    public CommentResponse addComment(UUID taskId, UUID authorId, CreateCommentRequest request) {
        Task task = getTaskOrThrow(taskId);
        User author = userRepository.findById(authorId)
                .orElseThrow(() -> new ResourceNotFoundException("User", authorId));

        Comment comment = Comment.builder()
                .task(task)
                .author(author)
                .body(request.body())
                .build();
        comment = commentRepository.save(comment);

        eventPublisher.publishEvent(new CommentAddedEvent(comment.getId(), taskId, task.getTeam().getId(), authorId));
        return commentMapper.toResponse(comment);
    }

    @Transactional(readOnly = true)
    public PageResponse<CommentResponse> listComments(UUID taskId, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "createdAt"));
        var result = commentRepository.findByTaskId(taskId, pageable).map(commentMapper::toResponse);
        return PageResponse.from(result);
    }

    public CommentResponse updateComment(UUID commentId, UUID actorId, UpdateCommentRequest request) {
        Comment comment = getCommentOrThrow(commentId);
        if (!comment.getAuthor().getId().equals(actorId)) {
            throw new ForbiddenOperationException("Only the comment author can edit this comment");
        }
        comment.setBody(request.body());
        comment.setEdited(true);
        return commentMapper.toResponse(commentRepository.save(comment));
    }

    public void deleteComment(UUID commentId, UUID actorId) {
        Comment comment = getCommentOrThrow(commentId);
        boolean isAuthor = comment.getAuthor().getId().equals(actorId);
        if (!isAuthor && !teamSecurity.hasRole(comment.getTask().getTeam().getId(), actorId, TeamRole.ADMIN)) {
            throw new ForbiddenOperationException("Only the comment author or a team admin/owner can delete this comment");
        }
        commentRepository.delete(comment);
    }

    private Task getTaskOrThrow(UUID taskId) {
        return taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task", taskId));
    }

    private Comment getCommentOrThrow(UUID commentId) {
        return commentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment", commentId));
    }
}
