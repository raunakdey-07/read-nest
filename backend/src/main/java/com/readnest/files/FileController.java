package com.readnest.files;

import com.readnest.common.ApiException;
import com.readnest.common.AuthUser;
import com.readnest.common.Role;
import com.readnest.kyc.OwnerKyc;
import com.readnest.kyc.OwnerKycRepository;
import com.readnest.library.LibraryService;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.TimeUnit;

/**
 * Serves uploaded files.
 *   GET /api/media/{name}                      library photos - public
 *   GET /api/libraries/{id}/upi-qr             owner's payment QR - public for approved libraries
 *   GET /api/files/kyc/{ownerId}/{doc}         Aadhaar / PAN / UPI QR - only that owner or an admin
 */
@RestController
public class FileController {

    private final FileStorageService files;
    private final OwnerKycRepository kycRepo;
    private final LibraryService libraries;

    public FileController(FileStorageService files, OwnerKycRepository kycRepo, LibraryService libraries) {
        this.files = files;
        this.kycRepo = kycRepo;
        this.libraries = libraries;
    }

    @GetMapping("/api/media/{name}")
    public ResponseEntity<Resource> media(@PathVariable String name) {
        return ResponseEntity.ok()
                .contentType(FileStorageService.typeOf(name))
                .cacheControl(CacheControl.maxAge(7, TimeUnit.DAYS))
                .body(files.load(FileStorageService.MEDIA, name));
    }

    @GetMapping("/api/libraries/{id}/upi-qr")
    public ResponseEntity<Resource> upiQr(@PathVariable Long id) {
        String name = libraries.upiQrFileOf(id);
        return ResponseEntity.ok().contentType(FileStorageService.typeOf(name)).body(files.load(FileStorageService.KYC, name));
    }

    /** doc = aadhaar | pan | upi */
    @GetMapping("/api/files/kyc/{ownerId}/{doc}")
    public ResponseEntity<Resource> kycFile(@AuthenticationPrincipal AuthUser me, @PathVariable Long ownerId,
                                            @PathVariable String doc) {
        boolean allowed = me.role() == Role.ADMIN || (me.role() == Role.LIBRARIAN && me.staffId().equals(ownerId));
        if (!allowed) throw ApiException.forbidden("You can't view these documents");
        OwnerKyc k = kycRepo.findByOwnerId(ownerId).orElseThrow(() -> ApiException.notFound("No documents"));
        String name = switch (doc) {
            case "aadhaar" -> k.getAadhaarFile();
            case "pan" -> k.getPanFile();
            case "upi" -> k.getUpiQrFile();
            default -> null;
        };
        if (name == null) throw ApiException.notFound("No such document");
        return ResponseEntity.ok()
                .contentType(FileStorageService.typeOf(name))
                .cacheControl(CacheControl.noStore())
                .body(files.load(FileStorageService.KYC, name));
    }
}
