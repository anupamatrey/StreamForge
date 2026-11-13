package com.anupam.claimsai.storage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;

import com.anupam.claimsai.config.ClaimsStorageProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalDiskFileStorageServiceTest {

    @TempDir
    Path tmp;

    @Test
    void storesAndReadsBack() throws IOException {
        var storage = new LocalDiskFileStorageService(new ClaimsStorageProperties(tmp.toString()));
        byte[] data = {1, 2, 3, 4};

        String key = storage.store(UUID.randomUUID(), UUID.randomUUID(), "photo.JPG", new ByteArrayInputStream(data));

        assertArrayEquals(data, storage.open(key).readAllBytes());
        storage.delete(key);
        assertThrows(StorageException.class, () -> storage.open(key));
    }

    @Test
    void rejectsPathTraversalKeys() {
        var storage = new LocalDiskFileStorageService(new ClaimsStorageProperties(tmp.toString()));

        assertThrows(StorageException.class, () -> storage.open("../../etc/passwd"));
    }

    @Test
    void dropsUnsafeExtension() {
        var storage = new LocalDiskFileStorageService(new ClaimsStorageProperties(tmp.toString()));

        String key = storage.store(UUID.randomUUID(), UUID.randomUUID(), "x.../..\\evil", new ByteArrayInputStream(new byte[]{1}));

        org.junit.jupiter.api.Assertions.assertFalse(key.contains(".."));
    }
}
