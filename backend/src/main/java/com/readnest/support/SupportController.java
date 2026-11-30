package com.readnest.support;

import com.readnest.common.AuthUser;
import com.readnest.support.SupportService.*;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Student:  GET/POST /api/consumer/tickets, POST /api/consumer/tickets/{id}/messages
 * Admin:    GET /api/admin/tickets?status=OPEN, POST /api/admin/tickets/{id}/reply
 */
@RestController
public class SupportController {

    private final SupportService service;

    public SupportController(SupportService service) {
        this.service = service;
    }

    @GetMapping("/api/consumer/tickets")
    public List<Complaint> mine(@AuthenticationPrincipal AuthUser me) {
        return service.mine(me);
    }

    @PostMapping("/api/consumer/tickets")
    public Complaint create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody TicketRequest r) {
        return service.create(me, r);
    }

    @PostMapping("/api/consumer/tickets/{id}/messages")
    public Complaint followUp(@AuthenticationPrincipal AuthUser me, @PathVariable String id, @RequestBody Map<String, String> body) {
        return service.followUp(me, id, body.get("text"));
    }

    @GetMapping("/api/admin/tickets")
    public List<Complaint> all(@RequestParam(required = false) String status) {
        return service.all(status);
    }

    @PostMapping("/api/admin/tickets/{id}/reply")
    public Complaint reply(@AuthenticationPrincipal AuthUser me, @PathVariable String id, @RequestBody ReplyRequest r) {
        return service.reply(me, id, r);
    }
}
