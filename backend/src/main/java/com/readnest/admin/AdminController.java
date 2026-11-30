package com.readnest.admin;

import com.readnest.admin.AdminDtos.*;
import com.readnest.kyc.KycService;
import com.readnest.kyc.KycService.KycView;
import com.readnest.kyc.KycStatus;
import com.readnest.library.LibraryDtos.LibraryView;
import com.readnest.library.LibraryService;
import com.readnest.library.LibraryStatus;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** ADMIN only (see SecurityConfig). */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService admin;
    private final LibraryService libraries;
    private final KycService kyc;

    public AdminController(AdminService admin, LibraryService libraries, KycService kyc) {
        this.admin = admin;
        this.libraries = libraries;
        this.kyc = kyc;
    }

    @GetMapping("/stats")
    public AdminStats stats() {
        return admin.stats();
    }

    /** GET /api/admin/libraries?status=PENDING  (no status = all) */
    @GetMapping("/libraries")
    public List<LibraryView> libraries(@RequestParam(required = false) LibraryStatus status) {
        return libraries.byStatus(status);
    }

    @PostMapping("/libraries/{id}/approve")
    public LibraryView approve(@PathVariable Long id) {
        return libraries.setStatus(id, LibraryStatus.APPROVED, null);
    }

    @PostMapping("/libraries/{id}/reject")
    public LibraryView reject(@PathVariable Long id, @RequestBody(required = false) RejectRequest r) {
        String reason = r == null || r.reason() == null || r.reason().isBlank() ? "Details could not be verified" : r.reason();
        return libraries.setStatus(id, LibraryStatus.REJECTED, reason);
    }

    @PostMapping("/libraries/{id}/suspend")
    public LibraryView suspend(@PathVariable Long id) {
        return libraries.setStatus(id, LibraryStatus.SUSPENDED, null);
    }

    // ---------- owner identity documents ----------

    /** GET /api/admin/kyc/7 - an owner's documents (Aadhaar shown masked). Files: /api/files/kyc/7/aadhaar|pan|upi */
    @GetMapping("/kyc/{ownerId}")
    public KycView kyc(@PathVariable Long ownerId) {
        return kyc.view(ownerId);
    }

    @PostMapping("/kyc/{ownerId}/verify")
    public KycView verifyKyc(@PathVariable Long ownerId) {
        return kyc.setStatus(ownerId, KycStatus.VERIFIED, null);
    }

    @PostMapping("/kyc/{ownerId}/reject")
    public KycView rejectKyc(@PathVariable Long ownerId, @RequestBody(required = false) RejectRequest r) {
        String reason = r == null || r.reason() == null || r.reason().isBlank() ? "Documents are unclear. Please upload again." : r.reason();
        return kyc.setStatus(ownerId, KycStatus.REJECTED, reason);
    }

    @GetMapping("/users")
    public List<UserRow> users() {
        return admin.users();
    }

    /** PATCH /api/admin/users/CONSUMER/65f.../active  { "active": false }  -> block a user */
    @PatchMapping("/users/{role}/{id}/active")
    public Map<String, Object> setActive(@PathVariable String role, @PathVariable String id,
                                         @Valid @RequestBody ActiveRequest r) {
        admin.setActive(role, id, r.active());
        return Map.of("ok", true);
    }
}
