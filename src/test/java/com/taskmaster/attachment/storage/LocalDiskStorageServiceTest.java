package com.taskmaster.attachment.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.taskmaster.common.exception.BadRequestException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class LocalDiskStorageServiceTest {

    @TempDir
    Path tempDir;

    private LocalDiskStorageService storageService;

    @BeforeEach
    void setUp() {
        StorageProperties properties = new StorageProperties();
        properties.getLocal().setBasePath(tempDir.toString());
        storageService = new LocalDiskStorageService(properties);
    }

    @Test
    void store_thenLoad_roundTripsFileContent() throws IOException {
        MockMultipartFile file = new MockMultipartFile("file", "notes.txt", "text/plain",
                "hello world".getBytes(StandardCharsets.UTF_8));

        String key = storageService.store(file, "task-1/notes.txt");

        try (InputStream in = storageService.load(key)) {
            assertThat(new String(in.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("hello world");
        }
    }

    @Test
    void delete_removesStoredFile() {
        MockMultipartFile file = new MockMultipartFile("file", "notes.txt", "text/plain", "data".getBytes());
        String key = storageService.store(file, "task-1/notes.txt");

        storageService.delete(key);

        assertThatThrownBy(() -> storageService.load(key)).isInstanceOf(java.io.UncheckedIOException.class);
    }

    @Test
    void delete_nonExistentKey_doesNotThrow() {
        storageService.delete("does/not/exist.txt");
    }

    @Test
    void store_rejectsPathTraversalKey() {
        MockMultipartFile file = new MockMultipartFile("file", "evil.txt", "text/plain", "data".getBytes());

        assertThatThrownBy(() -> storageService.store(file, "../../etc/passwd"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void load_rejectsPathTraversalKey() {
        assertThatThrownBy(() -> storageService.load("../../etc/passwd")).isInstanceOf(BadRequestException.class);
    }

    @Test
    void load_missingFile_throwsUncheckedIOException() {
        assertThatThrownBy(() -> storageService.load("nonexistent.txt"))
                .isInstanceOf(java.io.UncheckedIOException.class);
    }

    @Test
    void store_wrapsGenuineIOExceptionAsUnchecked() throws IOException {
        // Files.copy(..., REPLACE_EXISTING) throws DirectoryNotEmptyException (an IOException) if
        // the target already exists as a non-empty directory — a real, reproducible way to
        // exercise store()'s IOException-handling branch without mocking the filesystem.
        Path blocked = tempDir.resolve("blocked");
        Files.createDirectories(blocked);
        Files.writeString(blocked.resolve("existing.txt"), "occupied");
        MockMultipartFile file = new MockMultipartFile("file", "blocked", "text/plain", "new content".getBytes());

        assertThatThrownBy(() -> storageService.store(file, "blocked")).isInstanceOf(java.io.UncheckedIOException.class);
    }

    @Test
    void delete_genuineIOExceptionIsLoggedNotThrown() throws IOException {
        // Files.deleteIfExists on a non-empty directory throws DirectoryNotEmptyException;
        // delete() is documented to swallow-and-log IOExceptions rather than propagate them.
        Path blocked = tempDir.resolve("blocked-delete");
        Files.createDirectories(blocked);
        Files.writeString(blocked.resolve("file.txt"), "content");

        storageService.delete("blocked-delete");
    }
}
