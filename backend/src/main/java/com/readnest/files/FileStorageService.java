package com.readnest.files;

import com.readnest.common.ApiException;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import java.util.UUID;

/**
 * Checks and saves uploaded files:
 *   media  - library photos and 360° tour images (public)
 *   kyc    - Aadhaar, PAN and payment QR images (private: owner + admin only)
 * Only the random file name is stored in the database. WHERE the bytes go is the BlobStore:
 * a local folder (laptop) or S3 / R2 / MinIO (servers), see StorageConfig.
 */
@Service
public class FileStorageService {

    public static final String MEDIA = "media";
    public static final String KYC = "kyc";

    private static final Set<String> IMAGES = Set.of("image/jpeg", "image/png", "image/webp");
    private static final Set<String> IMAGES_AND_PDF = Set.of("image/jpeg", "image/png", "image/webp", "application/pdf");

    private final BlobStore store;

    public FileStorageService(BlobStore store) {
        this.store = store;
    }

    /** Saves the file and returns its new random name, e.g. "3f2a...c1.jpg". */
    public String save(MultipartFile file, String folder, boolean allowPdf) {
        if (file == null || file.isEmpty()) throw ApiException.badRequest("Please choose a file");
        String type = file.getContentType();
        Set<String> allowed = allowPdf ? IMAGES_AND_PDF : IMAGES;
        if (type == null || !allowed.contains(type)) {
            throw ApiException.badRequest("Only JPG, PNG or WEBP" + (allowPdf ? " images or PDF" : " images") + " are allowed");
        }
        String ext = switch (type) {
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            case "application/pdf" -> ".pdf";
            default -> ".jpg";
        };
        String name = UUID.randomUUID() + ext;
        try (InputStream in = file.getInputStream()) {
            store.put(folder, name, in, file.getSize(), type);
        } catch (IOException | RuntimeException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save the file");
        }
        return name;
    }

    public Resource load(String folder, String name) {
        // Only our own generated names are allowed - this blocks "../../" tricks
        if (name == null || !name.matches("[A-Za-z0-9-]+\\.(jpg|png|webp|pdf)")) throw ApiException.notFound("File not found");
        return store.get(folder, name);
    }

    public void delete(String folder, String name) {
        if (name == null || !name.matches("[A-Za-z0-9-]+\\.(jpg|png|webp|pdf)")) return;
        store.delete(folder, name);
    }

    public static MediaType typeOf(String name) {
        if (name.endsWith(".png")) return MediaType.IMAGE_PNG;
        if (name.endsWith(".webp")) return MediaType.parseMediaType("image/webp");
        if (name.endsWith(".pdf")) return MediaType.APPLICATION_PDF;
        return MediaType.IMAGE_JPEG;
    }
}
