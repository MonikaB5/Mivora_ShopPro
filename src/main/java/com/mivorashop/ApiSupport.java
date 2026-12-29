package com.mivorashop;

import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class ApiSupport {
    private ApiSupport() {}
    public static AppUser current(HttpSession session, UserRepository users) {
        Object id=session.getAttribute("userId");
        if (id==null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Please log in");
        AppUser user = users.findById((Long)id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Session expired"));
        if (!"ACTIVE".equals(user.status) && !"APPROVED".equals(user.status)) {
            session.invalidate();
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "This account is not active");
        }
        return user;
    }
    public static AppUser optionalCurrent(HttpSession session, UserRepository users) {
        if (session == null) return null;
        Object id = session.getAttribute("userId");
        if (!(id instanceof Long userId)) return null;
        return users.findById(userId)
                .filter(u -> "ACTIVE".equals(u.status) || "APPROVED".equals(u.status))
                .orElse(null);
    }
    public static AppUser requireRole(HttpSession session, UserRepository users, String role) {
        AppUser u=current(session,users);
        if (!role.equals(u.role)) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Access denied");
        return u;
    }
    public static AppUser requireApprovedSeller(HttpSession session, UserRepository users) {
        AppUser u=requireRole(session,users,"SELLER");
        if (!"APPROVED".equals(u.status)) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Seller account is awaiting admin approval");
        return u;
    }
}
