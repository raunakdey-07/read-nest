package com.readnest.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Keeps the admin API on its own port.
 * With app.admin-port=8082: /api/admin/** answers ONLY on port 8082 (404 on the main port 8080), so the
 * admin port can be closed to the internet with a firewall. Everything else works on both ports, because the
 * admin app also needs login, profile and notifications.
 * With app.admin-port=0 (tests, and hosts like Render that give one port) this filter does nothing.
 */
public class AdminPortFilter extends OncePerRequestFilter {

    private final int adminPort;

    public AdminPortFilter(int adminPort) {
        this.adminPort = adminPort;
    }

    /** true when this request must be refused. Public for the unit test. */
    public boolean blocked(String path, int localPort) {
        if (adminPort <= 0) return false;
        boolean adminPath = path.equals("/api/admin") || path.startsWith("/api/admin/");
        return adminPath && localPort != adminPort;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String path = req.getRequestURI().substring(req.getContextPath().length());
        if (blocked(path, req.getLocalPort())) {
            res.setStatus(404);
            res.setContentType("application/json");
            res.getWriter().write("{\"message\":\"Not found\"}");
            return;
        }
        chain.doFilter(req, res);
    }
}
