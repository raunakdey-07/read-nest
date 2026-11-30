package com.readnest.idempotency;

import com.readnest.common.AuthUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * "Do it once" for money actions. When the app sends an Idempotency-Key header with a POST
 * (booking, wallet top-up, online payment), the first answer is saved and the same answer is sent
 * again for a repeat - so a double tap or a retry after a dropped connection never books or charges twice.
 *   same key + same request, finished   -> the saved answer again (header Idempotent-Replayed: true)
 *   same key + same request, running    -> 409 "still being processed"
 *   same key + a different request      -> 422
 * Requests without the header work exactly as before. Runs after the login check, so keys are per user.
 */
public class IdempotencyFilter extends OncePerRequestFilter {

    public static final String HEADER = "Idempotency-Key";
    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9_-]{8,100}");
    private static final int MAX_REQUEST = 64 * 1024;

    private final IdempotencyService service;

    public IdempotencyFilter(IdempotencyService service) {
        this.service = service;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest req) {
        String path = req.getRequestURI().substring(req.getContextPath().length());
        String ct = req.getContentType() == null ? "" : req.getContentType();
        return !"POST".equals(req.getMethod()) || req.getHeader(HEADER) == null || !path.startsWith("/api/")
                || path.startsWith("/api/auth/") || path.equals("/api/payments/webhook") || ct.startsWith("multipart/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String key = req.getHeader(HEADER).trim();
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AuthUser user)) {
            chain.doFilter(req, res);   // only logged-in actions are protected; the normal login check decides the rest
            return;
        }
        if (!KEY.matcher(key).matches()) {
            write(res, 400, "{\"message\":\"Idempotency-Key must be 8-100 letters, digits, - or _\"}");
            return;
        }
        byte[] body = req.getInputStream().readNBytes(MAX_REQUEST + 1);
        if (body.length > MAX_REQUEST) {
            write(res, 413, "{\"message\":\"Request too large\"}");
            return;
        }
        String path = req.getRequestURI().substring(req.getContextPath().length());
        String id = IdempotencyService.sha256(user.role() + ":" + user.id() + ":" + key);
        String requestHash = IdempotencyService.sha256(req.getMethod() + " " + path + "\n" + new String(body, StandardCharsets.UTF_8));

        Optional<IdempotencyRecord> seen = service.find(id);
        if (seen.isPresent()) {
            replay(seen.get(), requestHash, res);
            return;
        }
        if (!service.claim(id, requestHash)) {
            Optional<IdempotencyRecord> other = service.find(id);
            if (other.isPresent()) replay(other.get(), requestHash, res);
            else write(res, 409, "{\"message\":\"This request is still being processed. Please wait a moment.\"}");
            return;
        }

        ContentCachingResponseWrapper out = new ContentCachingResponseWrapper(res);
        try {
            chain.doFilter(new CachedBodyRequest(req, body), out);
        } catch (IOException | ServletException | RuntimeException e) {
            service.release(id);
            throw e;
        }
        int status = out.getStatus();
        if (status >= 500) {
            service.release(id);   // our fault: the app may try again with the same key
        } else {
            service.complete(id, status, new String(out.getContentAsByteArray(), StandardCharsets.UTF_8), out.getContentType());
        }
        out.copyBodyToResponse();
    }

    private void replay(IdempotencyRecord r, String requestHash, HttpServletResponse res) throws IOException {
        if (!r.getRequestHash().equals(requestHash)) {
            write(res, 422, "{\"message\":\"This Idempotency-Key was already used for a different request\"}");
        } else if (r.getStatus() == 0) {
            write(res, 409, "{\"message\":\"This request is still being processed. Please wait a moment.\"}");
        } else {
            res.setHeader("Idempotent-Replayed", "true");
            String body = r.getResponseBody() != null ? r.getResponseBody() : "{\"message\":\"This request was already completed.\"}";
            res.setStatus(r.getStatus());
            res.setContentType(r.getContentType() != null ? r.getContentType() : "application/json");
            res.setCharacterEncoding("UTF-8");
            res.getWriter().write(body);
        }
    }

    private static void write(HttpServletResponse res, int status, String json) throws IOException {
        res.setStatus(status);
        res.setContentType("application/json");
        res.setCharacterEncoding("UTF-8");
        res.getWriter().write(json);
    }

    /** The request again, with its body read once and kept (so it could be hashed). */
    static class CachedBodyRequest extends HttpServletRequestWrapper {
        private final byte[] body;

        CachedBodyRequest(HttpServletRequest req, byte[] body) {
            super(req);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream in = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override public boolean isFinished() { return in.available() == 0; }
                @Override public boolean isReady() { return true; }
                @Override public void setReadListener(ReadListener l) { throw new UnsupportedOperationException(); }
                @Override public int read() { return in.read(); }
                @Override public int read(byte[] b, int off, int len) { return in.read(b, off, len); }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }

        @Override
        public int getContentLength() { return body.length; }

        @Override
        public long getContentLengthLong() { return body.length; }
    }
}
