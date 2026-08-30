package com.taskmaster.attachment.storage;

import com.taskmaster.common.exception.BadRequestException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class LocalDiskStorageService implements StorageService {

    private final StorageProperties storageProperties;

    @Override
    public String store(MultipartFile file, String suggestedKey) {
        try {
            Path baseDir = Path.of(storageProperties.getLocal().getBasePath()).toAbsolutePath().normalize();
            Files.createDirectories(baseDir);

            Path target = baseDir.resolve(suggestedKey).normalize();
            if (!target.startsWith(baseDir)) {
                throw new BadRequestException("Invalid file name");
            }
            Files.createDirectories(target.getParent());
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return suggestedKey;
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to store attachment", ex);
        }
    }

    @Override
    public InputStream load(String storageKey) {
        try {
            Path baseDir = Path.of(storageProperties.getLocal().getBasePath()).toAbsolutePath().normalize();
            Path target = baseDir.resolve(storageKey).normalize();
            if (!target.startsWith(baseDir)) {
                throw new BadRequestException("Invalid storage key");
            }
            return Files.newInputStream(target);
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to load attachment", ex);
        }
    }

    @Override
    public void delete(String storageKey) {
        try {
            Path baseDir = Path.of(storageProperties.getLocal().getBasePath()).toAbsolutePath().normalize();
            Path target = baseDir.resolve(storageKey).normalize();
            Files.deleteIfExists(target);
        } catch (IOException ex) {
            log.warn("Failed to delete attachment file for key {}: {}", storageKey, ex.getMessage());
        }
    }
}
