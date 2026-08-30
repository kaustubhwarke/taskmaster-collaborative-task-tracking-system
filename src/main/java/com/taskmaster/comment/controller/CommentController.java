package com.taskmaster.comment.controller;

import com.taskmaster.comment.dto.CommentResponse;
import com.taskmaster.comment.dto.CreateCommentRequest;
import com.taskmaster.comment.dto.UpdateCommentRequest;
import com.taskmaster.comment.service.CommentService;
import com.taskmaster.common.web.PageResponse;
import com.taskmaster.security.UserPrincipal;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class CommentController {

    private final CommentService commentService;

    @PostMapping("/tasks/{taskId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentResponse addComment(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID taskId,
                                        @Valid @RequestBody CreateCommentRequest request) {
        return commentService.addComment(taskId, principal.getId(), request);
    }

    @GetMapping("/tasks/{taskId}/comments")
    public PageResponse<CommentResponse> listComments(@PathVariable UUID taskId,
                                                         @RequestParam(defaultValue = "0") int page,
                                                         @RequestParam(defaultValue = "20") int size) {
        return commentService.listComments(taskId, page, size);
    }

    @PatchMapping("/comments/{commentId}")
    public CommentResponse updateComment(@AuthenticationPrincipal UserPrincipal principal,
                                           @PathVariable UUID commentId,
                                           @Valid @RequestBody UpdateCommentRequest request) {
        return commentService.updateComment(commentId, principal.getId(), request);
    }

    @DeleteMapping("/comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteComment(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID commentId) {
        commentService.deleteComment(commentId, principal.getId());
    }
}
