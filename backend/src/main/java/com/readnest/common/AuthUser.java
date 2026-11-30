package com.readnest.common;

/**
 * Who is calling the API. Built from the JWT token on every request.
 * In a controller, get it with:  @AuthenticationPrincipal AuthUser me
 *
 * id is the MongoDB id for consumers, or the SQLite id (as text) for librarians/admins.
 */
public record AuthUser(String id, Role role, String name, String email) {

    public Long staffId() {
        return Long.valueOf(id);
    }
}
