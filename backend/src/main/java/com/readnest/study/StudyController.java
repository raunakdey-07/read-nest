package com.readnest.study;

import com.readnest.common.AuthUser;
import com.readnest.study.StudyService.StudyView;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** GET /api/consumer/study, POST /api/consumer/study/sessions {minutes,label}, PUT /api/consumer/study/goal {minutes} */
@RestController
@RequestMapping("/api/consumer/study")
public class StudyController {

    private final StudyService service;

    public StudyController(StudyService service) {
        this.service = service;
    }

    @GetMapping
    public StudyView view(@AuthenticationPrincipal AuthUser me) {
        return service.view(me.id());
    }

    @PostMapping("/sessions")
    public StudyView log(@AuthenticationPrincipal AuthUser me, @RequestBody Map<String, Object> body) {
        Object m = body.get("minutes");
        return service.log(me.id(), m instanceof Number n ? n.intValue() : 0, (String) body.get("label"));
    }

    @PutMapping("/goal")
    public StudyView goal(@AuthenticationPrincipal AuthUser me, @RequestBody Map<String, Integer> body) {
        Integer m = body.get("minutes");
        return service.setGoal(me.id(), m == null ? 0 : m);
    }
}
