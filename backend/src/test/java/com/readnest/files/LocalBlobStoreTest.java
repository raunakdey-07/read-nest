package com.readnest.files;

import com.readnest.common.ApiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Saving, reading and deleting uploads through the BlobStore (local folder here; S3 in the cloud check). */
@DisplayName("File storage (SCL)")
class LocalBlobStoreTest {

    @TempDir
    Path dir;

    @Test
    @DisplayName("TC-SCL-017 · A saved file can be read back and deleted")
    void putGetDelete() throws Exception {
        LocalBlobStore store = new LocalBlobStore(dir.toString());
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};
        store.put(FileStorageService.MEDIA, "a1b2.png", new ByteArrayInputStream(png), png.length, "image/png");
        assertArrayEquals(png, store.get(FileStorageService.MEDIA, "a1b2.png").getInputStream().readAllBytes());
        store.delete(FileStorageService.MEDIA, "a1b2.png");
        ApiException e = assertThrows(ApiException.class, () -> store.get(FileStorageService.MEDIA, "a1b2.png"));
        assertEquals(404, e.getStatus().value());
    }

    @Test
    @DisplayName("TC-SCL-018 · S3 keys are prefix + folder + name (media/ and kyc/ kept apart)")
    void s3Keys() {
        S3BlobStore s3 = new S3BlobStore(null, "bucket", "prod", false);
        assertEquals("prod/kyc/x.png", s3.key(FileStorageService.KYC, "x.png"));
        assertEquals("media/y.jpg", new S3BlobStore(null, "bucket", "", false).key(FileStorageService.MEDIA, "y.jpg"));
    }
}
