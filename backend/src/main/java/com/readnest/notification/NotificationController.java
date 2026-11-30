package com.readnest.notification;

import com.readnest.common.AuthUser;
import com.readnest.notification.NotificationService.NotificationView;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** The bell: works for all three roles (each sees only their own). */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    public List<NotificationView> mine(@AuthenticationPrincipal AuthUser me) {
        return service.mine(me);
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unread(@AuthenticationPrincipal AuthUser me) {
        return Map.of("count", service.unread(me));
    }

    @PostMapping("/read-all")
    public Map<String, Boolean> readAll(@AuthenticationPrincipal AuthUser me) {
        service.markAllRead(me);
        return Map.of("ok", true);
    }
}
