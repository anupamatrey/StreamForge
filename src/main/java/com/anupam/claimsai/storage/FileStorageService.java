package com.anupam.claimsai.storage;

import java.io.InputStream;
import java.util.UUID;

/** Storage abstraction; keys are opaque so an S3 implementation can replace the local one. */
public interface FileStorageService {

    /** Stores the content and returns the storage key to persist in the database. */
    String store(UUID claimId, UUID fileId, String originalFilename, InputStream content);

    InputStream open(String storageKey);

    void delete(String storageKey);
}
