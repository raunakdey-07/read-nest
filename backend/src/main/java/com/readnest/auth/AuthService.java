package com.readnest.auth;

import com.readnest.auth.AuthDtos.*;
import com.readnest.common.ApiException;
import com.readnest.common.AuthUser;
import com.readnest.common.Role;
import com.readnest.consumer.Consumer;
import com.readnest.consumer.ConsumerRepository;
import com.readnest.security.JwtService;
import com.readnest.staff.StaffRepository;
import com.readnest.staff.StaffUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Register / login / profile for all three roles.
 * The ROLE decides the database:  CONSUMER -> MongoDB,  LIBRARIAN & ADMIN -> SQLite.
 */
@Service
public class AuthService {

    private final ConsumerRepository consumers;
    private final StaffRepository staff;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final String adminInviteCode;
    /** false on a real server until ADMIN_INVITE_CODE is set to a secret value (see ProductionChecks) */
    private final boolean adminSignupOpen;

    public AuthService(ConsumerRepository consumers, StaffRepository staff, PasswordEncoder encoder,
                       JwtService jwt, @Value("${app.admin.invite-code}") String adminInviteCode,
                       @Value("${app.env:dev}") String env) {
        this.consumers = consumers;
        this.staff = staff;
        this.encoder = encoder;
        this.jwt = jwt;
        this.adminInviteCode = adminInviteCode;
        this.adminSignupOpen = com.readnest.config.ProductionChecks.adminSignupOpen(env, adminInviteCode);
    }

    public AuthResponse register(RegisterRequest r) {
        String email = r.email().trim().toLowerCase();

        if (r.role() == Role.CONSUMER) {
            if (consumers.existsByEmail(email)) throw ApiException.conflict("An account with this email already exists");
            Consumer c = new Consumer();
            c.setName(r.name().trim());
            c.setEmail(email);
            c.setPhone(r.phone());
            c.setPasswordHash(encoder.encode(r.password()));
            c.setCity(r.city());
            c.setLat(r.lat());
            c.setLng(r.lng());
            c = consumers.save(c);
            return respond(toProfile(c));
        }

        if (r.role() == Role.ADMIN && !adminSignupOpen) {
            throw ApiException.forbidden("Admin sign-up is closed on this server");
        }
        if (r.role() == Role.ADMIN && !adminInviteCode.equals(r.adminCode())) {
            throw ApiException.forbidden("Wrong admin invite code");
        }
        if (staff.existsByEmail(email)) throw ApiException.conflict("An account with this email already exists");
        StaffUser u = new StaffUser();
        u.setName(r.name().trim());
        u.setEmail(email);
        u.setPhone(r.phone());
        u.setPasswordHash(encoder.encode(r.password()));
        u.setRole(r.role());
        u.setCity(r.city());
        u.setLat(r.lat());
        u.setLng(r.lng());
        u = staff.save(u);
        return respond(toProfile(u));
    }

    public AuthResponse login(LoginRequest r) {
        String email = r.email().trim().toLowerCase();
        if (r.role() == Role.CONSUMER) {
            Consumer c = consumers.findByEmail(email)
                    .orElseThrow(() -> ApiException.unauthorized("Wrong email or password"));
            checkPassword(r.password(), c.getPasswordHash());
            if (!c.isActive()) throw ApiException.forbidden("This account has been blocked by an admin");
            return respond(toProfile(c));
        }
        StaffUser u = staff.findByEmail(email)
                .filter(s -> s.getRole() == r.role())
                .orElseThrow(() -> ApiException.unauthorized("Wrong email or password"));
        checkPassword(r.password(), u.getPasswordHash());
        if (!u.isActive()) throw ApiException.forbidden("This account has been blocked by an admin");
        return respond(toProfile(u));
    }

    public ProfileDto me(AuthUser me) {
        if (me.role() == Role.CONSUMER) {
            return toProfile(consumers.findById(me.id()).orElseThrow(() -> ApiException.notFound("User not found")));
        }
        return toProfile(staff.findById(me.staffId()).orElseThrow(() -> ApiException.notFound("User not found")));
    }

    public ProfileDto update(AuthUser me, UpdateProfileRequest r) {
        if (me.role() == Role.CONSUMER) {
            Consumer c = consumers.findById(me.id()).orElseThrow(() -> ApiException.notFound("User not found"));
            c.setName(r.name().trim());
            c.setPhone(r.phone());
            c.setCity(r.city());
            if (r.lat() != null && r.lng() != null) { c.setLat(r.lat()); c.setLng(r.lng()); }
            return toProfile(consumers.save(c));
        }
        StaffUser u = staff.findById(me.staffId()).orElseThrow(() -> ApiException.notFound("User not found"));
        u.setName(r.name().trim());
        u.setPhone(r.phone());
        u.setCity(r.city());
        if (r.lat() != null && r.lng() != null) { u.setLat(r.lat()); u.setLng(r.lng()); }
        return toProfile(staff.save(u));
    }

    // ---------- email codes ----------

    /** Does an ACTIVE account with this role + email exist? (used by OTP; never told to the caller) */
    public boolean accountExists(Role role, String email) {
        String e = email.trim().toLowerCase();
        if (role == Role.CONSUMER) return consumers.findByEmail(e).filter(Consumer::isActive).isPresent();
        return staff.findByEmail(e).filter(s -> s.getRole() == role && s.isActive()).isPresent();
    }

    /** Log in after the email code was checked. Also marks the email as verified. */
    public AuthResponse loginVerified(Role role, String email) {
        String e = email.trim().toLowerCase();
        if (role == Role.CONSUMER) {
            Consumer c = consumers.findByEmail(e).orElseThrow(() -> ApiException.unauthorized("Wrong code"));
            if (!c.isActive()) throw ApiException.forbidden("This account has been blocked by an admin");
            c.setEmailVerified(true);
            return respond(toProfile(consumers.save(c)));
        }
        StaffUser u = staff.findByEmail(e).filter(s -> s.getRole() == role)
                .orElseThrow(() -> ApiException.unauthorized("Wrong code"));
        if (!u.isActive()) throw ApiException.forbidden("This account has been blocked by an admin");
        u.setEmailVerified(true);
        return respond(toProfile(staff.save(u)));
    }

    public ProfileDto markVerified(AuthUser me) {
        if (me.role() == Role.CONSUMER) {
            Consumer c = consumers.findById(me.id()).orElseThrow(() -> ApiException.notFound("User not found"));
            c.setEmailVerified(true);
            return toProfile(consumers.save(c));
        }
        StaffUser u = staff.findById(me.staffId()).orElseThrow(() -> ApiException.notFound("User not found"));
        u.setEmailVerified(true);
        return toProfile(staff.save(u));
    }

    /** A fresh access token for an existing account (after a refresh). Blocked accounts are refused. */
    public AuthResponse respondFor(Role role, String userId) {
        if (role == Role.CONSUMER) {
            Consumer c = consumers.findById(userId).orElseThrow(() -> ApiException.unauthorized("Please log in again"));
            if (!c.isActive()) throw ApiException.forbidden("This account has been blocked by an admin");
            return respond(toProfile(c));
        }
        StaffUser u = staff.findById(Long.valueOf(userId)).filter(x -> x.getRole() == role)
                .orElseThrow(() -> ApiException.unauthorized("Please log in again"));
        if (!u.isActive()) throw ApiException.forbidden("This account has been blocked by an admin");
        return respond(toProfile(u));
    }

    // ---------- helpers ----------

    private void checkPassword(String raw, String hash) {
        if (!encoder.matches(raw, hash)) throw ApiException.unauthorized("Wrong email or password");
    }

    private AuthResponse respond(ProfileDto p) {
        String token = jwt.create(new AuthUser(p.id(), p.role(), p.name(), p.email()));
        return new AuthResponse(token, p);
    }

    private ProfileDto toProfile(Consumer c) {
        return new ProfileDto(c.getId(), Role.CONSUMER, c.getName(), c.getEmail(), c.getPhone(),
                c.getCity(), c.getLat(), c.getLng(), c.getCreatedAt(), "MongoDB", c.isEmailVerified());
    }

    private ProfileDto toProfile(StaffUser u) {
        return new ProfileDto(String.valueOf(u.getId()), u.getRole(), u.getName(), u.getEmail(), u.getPhone(),
                u.getCity(), u.getLat(), u.getLng(), u.getCreatedAt(), "SQLite", u.isEmailVerified());
    }
}
