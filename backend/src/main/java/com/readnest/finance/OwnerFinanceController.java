package com.readnest.finance;

import com.readnest.common.AuthUser;
import com.readnest.finance.OwnerFinanceService.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Librarian: GET /api/owner/earnings, GET /api/owner/insights, GET/PUT /api/owner/bank */
@RestController
@RequestMapping("/api/owner")
public class OwnerFinanceController {

    private final OwnerFinanceService service;

    public OwnerFinanceController(OwnerFinanceService service) {
        this.service = service;
    }

    @GetMapping("/earnings")
    public Earnings earnings(@AuthenticationPrincipal AuthUser me) {
        return service.earnings(me.staffId());
    }

    @GetMapping("/insights")
    public Insights insights(@AuthenticationPrincipal AuthUser me) {
        return service.insights(me.staffId());
    }

    @GetMapping("/bank")
    public BankView bank(@AuthenticationPrincipal AuthUser me) {
        return service.bank(me.staffId());
    }

    @PutMapping("/bank")
    public BankView saveBank(@AuthenticationPrincipal AuthUser me, @RequestBody BankRequest r) {
        return service.saveBank(me.staffId(), r);
    }
}
