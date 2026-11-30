package com.readnest.auth;

import com.readnest.auth.AuthDtos.*;
import com.readnest.common.AuthUser;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class AuthController {

    private final AuthService auth;
    private final OtpService otp;
    // 10 password tries per 15 minutes per IP + email; 20 code requests per hour per IP (memory or Redis, see RateLimits)
    private final com.readnest.common.RateLimiter loginLimit;
    private final com.readnest.common.RateLimiter otpLimit;
    private final RefreshTokenService refresh;
    private final boolean prod;

    static final String COOKIE = "rn_refresh";

    public AuthController(AuthService auth, OtpService otp, com.readnest.common.RateLimits limits, RefreshTokenService refresh,
                          @org.springframework.beans.factory.annotation.Value("${app.env:dev}") String env) {
        this.auth = auth;
        this.otp = otp;
        this.loginLimit = limits.login;
        this.otpLimit = limits.otp;
        this.refresh = refresh;
        this.prod = com.readnest.config.ProductionChecks.isProd(env);
    }

    /** Sends the "stay logged in" cookie: HttpOnly (scripts can't read it), only to /api/auth, never to other sites. */
    private AuthResponse withRefreshCookie(AuthResponse r, jakarta.servlet.http.HttpServletRequest req, jakarta.servlet.http.HttpServletResponse res) {
        RefreshTokenService.Issued t = refresh.issue(r.user().role(), r.user().id());
        setCookie(res, req, t.token(), t.maxAgeSeconds());
        return r;
    }

    private void setCookie(jakarta.servlet.http.HttpServletResponse res, jakarta.servlet.http.HttpServletRequest req, String value, long maxAge) {
        org.springframework.http.ResponseCookie c = org.springframework.http.ResponseCookie.from(COOKIE, value)
                .httpOnly(true).secure(prod || req.isSecure()).sameSite("Strict").path("/api/auth").maxAge(maxAge).build();
        res.addHeader(org.springframework.http.HttpHeaders.SET_COOKIE, c.toString());
    }

    private static String cookie(jakarta.servlet.http.HttpServletRequest req) {
        if (req.getCookies() == null) return null;
        for (jakarta.servlet.http.Cookie c : req.getCookies()) if (COOKIE.equals(c.getName())) return c.getValue();
        return null;
    }

    private static String ip(jakarta.servlet.http.HttpServletRequest req) {
        return req.getRemoteAddr();
    }

    /** POST /api/auth/register  { role, name, email, password, ... } */
    @PostMapping("/auth/register")
    public AuthResponse register(@Valid @RequestBody RegisterRequest request, jakarta.servlet.http.HttpServletRequest req,
                                 jakarta.servlet.http.HttpServletResponse res) {
        return withRefreshCookie(auth.register(request), req, res);
    }

    /** POST /api/auth/login  { role, email, password } */
    @PostMapping("/auth/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request, jakarta.servlet.http.HttpServletRequest req,
                              jakarta.servlet.http.HttpServletResponse res) {
        if (!loginLimit.tryAcquire(ip(req) + ":" + request.email().toLowerCase())) {
            throw com.readnest.common.ApiException.badRequest("Too many login attempts. Wait 15 minutes or log in with an email code.");
        }
        return withRefreshCookie(auth.login(request), req, res);
    }

    /** POST /api/auth/refresh  - new access token from the refresh cookie (the cookie is replaced too) */
    @PostMapping("/auth/refresh")
    public AuthResponse refresh(jakarta.servlet.http.HttpServletRequest req, jakarta.servlet.http.HttpServletResponse res) {
        RefreshTokenService.Rotated t = refresh.rotate(cookie(req));
        AuthResponse r = auth.respondFor(t.role(), t.userId());
        setCookie(res, req, t.token(), t.maxAgeSeconds());
        return r;
    }

    /** POST /api/auth/logout  - ends this device's login: the refresh cookie stops working and is removed */
    @PostMapping("/auth/logout")
    public java.util.Map<String, Object> logout(jakarta.servlet.http.HttpServletRequest req, jakarta.servlet.http.HttpServletResponse res) {
        refresh.revoke(cookie(req));
        setCookie(res, req, "", 0);
        return java.util.Map.of("ok", true);
    }

    /** POST /api/auth/otp/request { role, email }  - emails a 6-digit login code */
    @PostMapping("/auth/otp/request")
    public OtpSent otpRequest(@Valid @RequestBody OtpRequest r, jakarta.servlet.http.HttpServletRequest req) {
        if (!otpLimit.tryAcquire(ip(req))) throw com.readnest.common.ApiException.badRequest("Too many requests. Try again later.");
        return otp.send("LOGIN", r.role(), r.email(), auth.accountExists(r.role(), r.email()));
    }

    /** POST /api/auth/otp/login { role, email, code }  - log in with the code */
    @PostMapping("/auth/otp/login")
    public AuthResponse otpLogin(@Valid @RequestBody OtpLoginRequest r, jakarta.servlet.http.HttpServletRequest req,
                                 jakarta.servlet.http.HttpServletResponse res) {
        otp.check("LOGIN", r.role(), r.email(), r.code());
        return withRefreshCookie(auth.loginVerified(r.role(), r.email()), req, res);
    }

    /** POST /api/me/verify-email  - send a code to my own email */
    @PostMapping("/me/verify-email")
    public OtpSent verifyEmailSend(@AuthenticationPrincipal AuthUser me) {
        return otp.send("VERIFY", me.role(), me.email(), true);
    }

    /** POST /api/me/verify-email/confirm { code } */
    @PostMapping("/me/verify-email/confirm")
    public ProfileDto verifyEmailConfirm(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody CodeRequest r) {
        otp.check("VERIFY", me.role(), me.email(), r.code());
        return auth.markVerified(me);
    }

    /** GET /api/me  - who am I? (needs token) */
    @GetMapping("/me")
    public ProfileDto me(@AuthenticationPrincipal AuthUser me) {
        return auth.me(me);
    }

    /** PUT /api/me  - edit my profile / save my location */
    @PutMapping("/me")
    public ProfileDto update(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody UpdateProfileRequest request) {
        return auth.update(me, request);
    }
}
