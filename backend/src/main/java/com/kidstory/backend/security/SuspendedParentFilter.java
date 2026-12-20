package com.kidstory.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Yönetici bir ebeveyni askıya aldığında açık oturumu bir sonraki istekte kapanır:
 * web oturumu silinip giriş sayfasına yönlendirilir, mobil istek 401 alır.
 */
public class SuspendedParentFilter extends OncePerRequestFilter {

    private final AccountActivityService activity;

    public SuspendedParentFilter(AccountActivityService activity) {
        this.activity = activity;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Long parentId = parentId(SecurityContextHolder.getContext().getAuthentication());
        if (parentId != null && !activity.parentActive(parentId)) {
            SecurityContextHolder.clearContext();
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            if (request.getRequestURI().startsWith(request.getContextPath() + "/api/")) {
                response.sendError(HttpStatus.UNAUTHORIZED.value(), "Hesap askıya alındı");
            } else {
                response.sendRedirect(request.getContextPath() + "/login?suspended");
            }
            return;
        }
        chain.doFilter(request, response);
    }

    private static Long parentId(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            return null;
        }
        Object principal = auth.getPrincipal();
        if (principal instanceof AppUser user && com.kidstory.backend.entity.Role.PARENT.equals(user.role())) {
            return user.id();
        }
        if (principal instanceof Jwt jwt && auth.getAuthorities().stream().anyMatch(a -> com.kidstory.backend.entity.Role.PARENT.equals(a.getAuthority()))) {
            return Long.valueOf(jwt.getSubject());
        }
        return null;
    }
}
