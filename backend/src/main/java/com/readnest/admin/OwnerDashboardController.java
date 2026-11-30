package com.readnest.admin;

import com.readnest.admin.AdminDtos.OwnerStats;
import com.readnest.common.AuthUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Librarian dashboard numbers: GET /api/owner/stats */
@RestController
public class OwnerDashboardController {

    private final AdminService service;

    public OwnerDashboardController(AdminService service) {
        this.service = service;
    }

    @GetMapping("/api/owner/stats")
    public OwnerStats stats(@AuthenticationPrincipal AuthUser me) {
        return service.ownerStats(me.staffId());
    }
}
