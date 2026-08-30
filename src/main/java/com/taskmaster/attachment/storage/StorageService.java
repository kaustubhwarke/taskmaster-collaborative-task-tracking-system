package com.taskmaster.attachment.storage;

import java.io.InputStream;
import org.springframework.web.multipart.MultipartFile;

/**
 * Storage abstraction for attachment file bytes, decoupled from the metadata persisted in
 * {@code Attachment}. {@link LocalDiskStorageService} is the default (dev/single-node)
 * implementation; a future S3/GCS-backed implementation can be swapped in purely via
 * {@code taskmaster.storage.strategy} without touching {@code AttachmentService}.
 */
public interface StorageService {

    /**
     * Persists the file's bytes and returns an opaque storage key that {@link #load} can resolve.
     */
    String store(MultipartFile file, String suggestedKey);

    InputStream load(String storageKey);

    void delete(String storageKey);
}
