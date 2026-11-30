package com.readnest.files;

import com.readnest.common.ApiException;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;

import java.io.InputStream;
import java.net.URI;

/**
 * Files in S3-compatible storage, so every backend server sees the same files.
 *   AWS S3:        S3_BUCKET, S3_REGION (e.g. ap-south-1), keys from S3_ACCESS_KEY_ID / S3_SECRET_ACCESS_KEY or the server's IAM role
 *   Cloudflare R2: S3_ENDPOINT=https://<account>.r2.cloudflarestorage.com, S3_REGION=auto
 *   MinIO:         S3_ENDPOINT=http://minio:9000 (path-style addresses)
 * Objects are "<prefix>media/<name>" and "<prefix>kyc/<name>". The bucket stays PRIVATE: files are served
 * through the backend, which checks who may see KYC documents.
 */
public class S3BlobStore implements BlobStore {

    private final S3Client s3;
    private final String bucket;
    private final String prefix;
    private final boolean encrypt;

    public S3BlobStore(S3Client s3, String bucket, String prefix, boolean encrypt) {
        this.s3 = s3;
        this.bucket = bucket;
        this.prefix = prefix == null || prefix.isBlank() ? "" : (prefix.endsWith("/") ? prefix : prefix + "/");
        this.encrypt = encrypt;
    }

    public static S3Client client(String region, String endpoint, String accessKey, String secretKey, boolean pathStyle) {
        S3ClientBuilder b = S3Client.builder()
                .region(Region.of(region == null || region.isBlank() ? "us-east-1" : region))
                .forcePathStyle(pathStyle);
        if (endpoint != null && !endpoint.isBlank()) b.endpointOverride(URI.create(endpoint));
        if (accessKey != null && !accessKey.isBlank()) {
            b.credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey)));
        } else {
            b.credentialsProvider(DefaultCredentialsProvider.create());   // IAM role / environment
        }
        return b.build();
    }

    String key(String folder, String name) {
        return prefix + folder + "/" + name;
    }

    @Override
    public void put(String folder, String name, InputStream in, long size, String contentType) {
        PutObjectRequest.Builder req = PutObjectRequest.builder().bucket(bucket).key(key(folder, name)).contentType(contentType);
        if (encrypt) req.serverSideEncryption(ServerSideEncryption.AES256);
        s3.putObject(req.build(), RequestBody.fromInputStream(in, size));
    }

    @Override
    public Resource get(String folder, String name) {
        try {
            byte[] bytes = s3.getObjectAsBytes(GetObjectRequest.builder().bucket(bucket).key(key(folder, name)).build()).asByteArray();
            return new ByteArrayResource(bytes);   // files are at most 5 MB
        } catch (NoSuchKeyException e) {
            throw ApiException.notFound("File not found");
        }
    }

    @Override
    public void delete(String folder, String name) {
        try {
            s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key(folder, name)).build());
        } catch (RuntimeException ignored) {
            // not critical: a leftover file is harmless
        }
    }

    @Override
    public String describe() {
        return "s3 bucket " + bucket + (prefix.isEmpty() ? "" : " (prefix " + prefix + ")");
    }
}
