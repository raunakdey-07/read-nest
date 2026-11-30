package com.readnest.files;

import org.springframework.core.io.Resource;

import java.io.InputStream;

/**
 * Where uploaded files are kept. Two kinds:
 *   LocalBlobStore  - a folder on this computer (laptop, tests, one-server setups)
 *   S3BlobStore     - AWS S3, Cloudflare R2, MinIO or any S3-compatible storage (several servers)
 * Chosen by STORAGE_TYPE (local | s3), see StorageConfig.
 */
public interface BlobStore {

    void put(String folder, String name, InputStream in, long size, String contentType) throws java.io.IOException;

    /** The file, or ApiException 404 when it does not exist. */
    Resource get(String folder, String name);

    /** Removes the file; missing files are ignored. */
    void delete(String folder, String name);

    /** e.g. "local folder /app/uploads" or "s3 bucket readnest-files" (for the start-up log). */
    String describe();
}
