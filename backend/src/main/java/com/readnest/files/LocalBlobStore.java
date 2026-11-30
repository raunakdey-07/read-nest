package com.readnest.files;

import com.readnest.common.ApiException;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

/** Files in a folder on disk: uploads/media and uploads/kyc. */
public class LocalBlobStore implements BlobStore {

    private final Path root;

    public LocalBlobStore(String dir) throws IOException {
        this.root = Paths.get(dir).toAbsolutePath().normalize();
        Files.createDirectories(root.resolve(FileStorageService.MEDIA));
        Files.createDirectories(root.resolve(FileStorageService.KYC));
    }

    @Override
    public void put(String folder, String name, InputStream in, long size, String contentType) throws IOException {
        Files.copy(in, root.resolve(folder).resolve(name), StandardCopyOption.REPLACE_EXISTING);
    }

    @Override
    public Resource get(String folder, String name) {
        Path p = root.resolve(folder).resolve(name);
        if (!Files.exists(p)) throw ApiException.notFound("File not found");
        return new FileSystemResource(p);
    }

    @Override
    public void delete(String folder, String name) {
        try {
            Files.deleteIfExists(root.resolve(folder).resolve(name));
        } catch (IOException ignored) {
            // not critical
        }
    }

    @Override
    public String describe() {
        return "local folder " + root;
    }
}
