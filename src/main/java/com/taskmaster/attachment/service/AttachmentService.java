package com.taskmaster.attachment.service;

import com.taskmaster.attachment.domain.Attachment;
import com.taskmaster.attachment.dto.AttachmentResponse;
import com.taskmaster.attachment.mapper.AttachmentMapper;
import com.taskmaster.attachment.repository.AttachmentRepository;
import com.taskmaster.attachment.storage.StorageProperties;
import com.taskmaster.attachment.storage.StorageService;
import com.taskmaster.common.exception.BadRequestException;
import com.taskmaster.common.exception.ForbiddenOperationException;
import com.taskmaster.common.exception.ResourceNotFoundException;
import com.taskmaster.event.AttachmentUploadedEvent;
import com.taskmaster.security.TeamSecurity;
import com.taskmaster.task.domain.Task;
import com.taskmaster.task.repository.TaskRepository;
import com.taskmaster.team.domain.TeamRole;
import com.taskmaster.user.domain.User;
import com.taskmaster.user.repository.UserRepository;
import java.io.InputStream;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
@Transactional
public class AttachmentService {

    private final AttachmentRepository attachmentRepository;
    private final TaskRepository taskRepository;
    private final UserRepository userRepository;
    private final AttachmentMapper attachmentMapper;
    private final StorageService storageService;
    private final StorageProperties storageProperties;
    private final TeamSecurity teamSecurity;
    private final ApplicationEventPublisher eventPublisher;

    public AttachmentResponse upload(UUID taskId, UUID uploaderId, MultipartFile file) {
        if (file.isEmpty()) {
            throw new BadRequestException("Attachment file must not be empty");
        }
        if (file.getSize() > storageProperties.getMaxFileSizeBytes()) {
            throw new BadRequestException("Attachment exceeds the maximum allowed size");
        }

        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task", taskId));
        User uploader = userRepository.findById(uploaderId)
                .orElseThrow(() -> new ResourceNotFoundException("User", uploaderId));

        String originalName = StringUtils.cleanPath(
                file.getOriginalFilename() == null ? "file" : file.getOriginalFilename());
        String storageKey = taskId + "/" + UUID.randomUUID() + "-" + originalName;
        storageService.store(file, storageKey);

        Attachment attachment = Attachment.builder()
                .task(task)
                .uploadedBy(uploader)
                .fileName(originalName)
                .contentType(file.getContentType() == null ? "application/octet-stream" : file.getContentType())
                .sizeBytes(file.getSize())
                .storageKey(storageKey)
                .build();
        attachment = attachmentRepository.save(attachment);

        eventPublisher.publishEvent(
                new AttachmentUploadedEvent(attachment.getId(), taskId, task.getTeam().getId(), uploaderId));
        return attachmentMapper.toResponse(attachment);
    }

    @Transactional(readOnly = true)
    public List<AttachmentResponse> list(UUID taskId) {
        return attachmentRepository.findByTaskId(taskId).stream().map(attachmentMapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public LoadedAttachment download(UUID attachmentId) {
        Attachment attachment = getOrThrow(attachmentId);
        InputStream stream = storageService.load(attachment.getStorageKey());
        return new LoadedAttachment(attachment.getFileName(), attachment.getContentType(), stream);
    }

    public void delete(UUID attachmentId, UUID actorId) {
        Attachment attachment = getOrThrow(attachmentId);
        boolean isUploader = attachment.getUploadedBy().getId().equals(actorId);
        if (!isUploader && !teamSecurity.hasRole(attachment.getTask().getTeam().getId(), actorId, TeamRole.ADMIN)) {
            throw new ForbiddenOperationException("Only the uploader or a team admin/owner can delete this attachment");
        }
        storageService.delete(attachment.getStorageKey());
        attachmentRepository.delete(attachment);
    }

    private Attachment getOrThrow(UUID attachmentId) {
        return attachmentRepository.findById(attachmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment", attachmentId));
    }

    public record LoadedAttachment(String fileName, String contentType, InputStream content) {
    }
}
