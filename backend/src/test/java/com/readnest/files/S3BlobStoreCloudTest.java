package com.readnest.files;

import com.readnest.common.ApiException;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;

import java.io.ByteArrayInputStream;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** S3-compatible storage (MinIO in the cloud check). Runs with tag "cloud" and TEST_S3_ENDPOINT set. */
@Tag("cloud")
@DisplayName("S3 file storage (SCL)")
class S3BlobStoreCloudTest {

    @Test
    @DisplayName("TC-SCL-023 · S3: a file is saved, read back, deleted, and then reported missing")
    void roundTrip() throws Exception {
        String endpoint = System.getenv("TEST_S3_ENDPOINT");
        Assumptions.assumeTrue(endpoint != null && !endpoint.isBlank(), "needs TEST_S3_ENDPOINT");
        String bucket = System.getenv().getOrDefault("TEST_S3_BUCKET", "readnest-test");
        S3Client client = S3BlobStore.client("us-east-1", endpoint,
                System.getenv().getOrDefault("TEST_S3_ACCESS_KEY", "minioadmin"),
                System.getenv().getOrDefault("TEST_S3_SECRET_KEY", "minioadmin"), true);
        try {
            client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
        } catch (Exception e) {
            client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
        }
        S3BlobStore store = new S3BlobStore(client, bucket, "it-" + UUID.randomUUID(), false);
        byte[] data = "%PDF-1.4 test".getBytes();
        store.put(FileStorageService.KYC, "doc.pdf", new ByteArrayInputStream(data), data.length, "application/pdf");
        assertArrayEquals(data, store.get(FileStorageService.KYC, "doc.pdf").getInputStream().readAllBytes());
        store.delete(FileStorageService.KYC, "doc.pdf");
        ApiException e = assertThrows(ApiException.class, () -> store.get(FileStorageService.KYC, "doc.pdf"));
        assertEquals(404, e.getStatus().value());
    }
}
