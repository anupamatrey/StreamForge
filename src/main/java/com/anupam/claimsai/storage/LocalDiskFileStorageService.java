package com.anupam.claimsai.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.UUID;

import com.anupam.claimsai.config.ClaimsStorageProperties;
import org.springframework.stereotype.Service;

@Service
public class LocalDiskFileStorageService implements FileStorageService {

    private final Path root;

    public LocalDiskFileStorageService(ClaimsStorageProperties properties) {
        this.root = Path.of(properties.rootPath()).toAbsolutePath().normalize();
    }

    @Override
    public String store(UUID claimId, UUID fileId, String originalFilename, InputStream content) {
        String key = claimId + "/" + fileId + extensionOf(originalFilename);
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(content, target, StandardCopyOption.REPLACE_EXISTING);
            return key;
        } catch (IOException e) {
            throw new StorageException("Failed to store file", e);
        }
    }

    @Override
    public InputStream open(String storageKey) {
        try {
            return Files.newInputStream(resolve(storageKey));
        } catch (NoSuchFileException e) {
            throw new StorageException("Stored file not found: " + storageKey);
        } catch (IOException e) {
            throw new StorageException("Failed to read file", e);
        }
    }

    @Override
    public void delete(String storageKey) {
        try {
            Files.deleteIfExists(resolve(storageKey));
        } catch (IOException e) {
            throw new StorageException("Failed to delete file", e);
        }
    }

    private Path resolve(String key) {
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root)) {
            throw new StorageException("Invalid storage key");
        }
        return path;
    }

    // Only a short alphanumeric extension is kept; the rest of the client-supplied name is discarded.
    private static String extensionOf(String filename) {
        if (filename == null) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        String ext = filename.substring(dot + 1).toLowerCase(Locale.ROOT);
        return ext.matches("[a-z0-9]{1,8}") ? "." + ext : "";
    }
}
