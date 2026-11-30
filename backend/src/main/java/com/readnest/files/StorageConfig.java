package com.readnest.files;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

/**
 * STORAGE_TYPE=local (default): files in app.upload-dir (UPLOAD_DIR).
 * STORAGE_TYPE=s3: files in S3_BUCKET (AWS S3, Cloudflare R2, MinIO ...). Needed when more than one backend server runs.
 */
@Configuration
public class StorageConfig {

    private static final Logger log = LoggerFactory.getLogger(StorageConfig.class);

    @Bean
    public BlobStore blobStore(@Value("${app.storage.type:local}") String type,
                               @Value("${app.upload-dir:./uploads}") String dir,
                               @Value("${app.storage.s3.bucket:}") String bucket,
                               @Value("${app.storage.s3.region:}") String region,
                               @Value("${app.storage.s3.endpoint:}") String endpoint,
                               @Value("${app.storage.s3.access-key:}") String accessKey,
                               @Value("${app.storage.s3.secret-key:}") String secretKey,
                               @Value("${app.storage.s3.prefix:}") String prefix,
                               @Value("${app.storage.s3.path-style:}") String pathStyle,
                               @Value("${app.storage.s3.encrypt:false}") boolean encrypt) throws IOException {
        BlobStore store;
        if ("s3".equalsIgnoreCase(type.trim())) {
            if (bucket.isBlank()) throw new IllegalStateException("STORAGE_TYPE=s3 needs S3_BUCKET");
            boolean path = pathStyle.isBlank() ? !endpoint.isBlank() : Boolean.parseBoolean(pathStyle);
            store = new S3BlobStore(S3BlobStore.client(region, endpoint, accessKey, secretKey, path), bucket, prefix, encrypt);
        } else {
            store = new LocalBlobStore(dir);
        }
        log.info("Uploaded files are kept in {}", store.describe());
        return store;
    }
}
