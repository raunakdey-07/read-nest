package com.readnest.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * DAY 7: lets Spring Boot serve the built React app from src/main/resources/static.
 * A page like /c/bookings has no file on disk, so we send index.html and React Router shows the page.
 * Paths with a dot (main.js, logo.png) are real files and are served normally.
 */
@Controller
public class SpaForwardController {

    @GetMapping({"/{p1:[^\\.]*}", "/{p1:[^\\.]*}/{p2:[^\\.]*}", "/{p1:[^\\.]*}/{p2:[^\\.]*}/{p3:[^\\.]*}",
                 "/{p1:[^\\.]*}/{p2:[^\\.]*}/{p3:[^\\.]*}/{p4:[^\\.]*}"})
    public String forward() {
        return "forward:/index.html";
    }
}
