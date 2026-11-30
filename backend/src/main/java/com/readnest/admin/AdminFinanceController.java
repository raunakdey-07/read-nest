package com.readnest.admin;

import com.readnest.admin.AdminFinanceService.*;
import com.readnest.common.AuthUser;
import com.readnest.library.LibraryDtos.LibraryView;
import com.readnest.library.LibraryService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** ADMIN only: money, risk, ranking, analytics and CSV downloads under /api/admin. */
@RestController
@RequestMapping("/api/admin")
public class AdminFinanceController {

    private final AdminFinanceService service;
    private final LibraryService libraries;

    public AdminFinanceController(AdminFinanceService service, LibraryService libraries) {
        this.service = service;
        this.libraries = libraries;
    }

    @GetMapping("/settings")
    public Settings settings() {
        return service.settings();
    }

    @PutMapping("/settings")
    public Settings saveSettings(@RequestBody Settings s) {
        return service.saveSettings(s);
    }

    /** {"percent": 8} sets an override, {"percent": null} goes back to the platform default */
    @PatchMapping("/libraries/{id}/commission")
    public LibraryView commission(@PathVariable Long id, @RequestBody Map<String, Integer> body) {
        return libraries.setCommission(id, body.get("percent"));
    }

    @PatchMapping("/libraries/{id}/boost")
    public LibraryView boost(@PathVariable Long id, @RequestBody Map<String, Integer> body) {
        Integer b = body.get("boost");
        return libraries.setBoost(id, b == null ? 0 : b);
    }

    @GetMapping("/transactions")
    public List<TxRow> transactions() {
        return service.transactions();
    }

    @GetMapping("/refunds")
    public List<TxRow> refunds() {
        return service.refundsDue();
    }

    @PostMapping("/refunds/{bookingId}/done")
    public TxRow refunded(@PathVariable Long bookingId) {
        return service.markRefunded(bookingId);
    }

    @GetMapping("/alerts")
    public List<Alert> alerts() {
        return service.alerts();
    }

    @PostMapping("/alerts/action")
    public Map<String, Object> action(@AuthenticationPrincipal AuthUser me, @RequestBody Map<String, String> body) {
        service.actionAlert(me, body.get("key"), body.get("note"));
        return Map.of("ok", true);
    }

    @GetMapping("/ranking")
    public List<RankRow> ranking() {
        return service.ranking();
    }

    @GetMapping("/analytics")
    public Analytics analytics() {
        return service.analytics();
    }

    /** GET /api/admin/reports/bookings  (bookings | transactions | libraries | users) -> CSV file */
    @GetMapping("/reports/{type}")
    public ResponseEntity<String> report(@PathVariable String type) {
        String file = "readnest-" + type + "-" + LocalDate.now() + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file + "\"")
                .contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
                .body("﻿" + service.csv(type));       // BOM so Excel shows ₹ and Indian names correctly
    }
}
