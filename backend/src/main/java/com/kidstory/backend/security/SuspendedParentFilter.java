package com.kidstory.backend.security;

import com.kidstory.backend.entity.Role;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Yönetici bir ebeveyni askıya aldığında açık oturumu bir sonraki istekte kapanır:
 * web oturumu silinip giriş sayfasına yönlendirilir, mobil istek 401 alır.
 * Parola değişince ya da "her yerden çıkış" yapılınca da oturum sürümü artar ve eski sürümlü oturumlar aynı yolla kapanır.
 * Yönetici hesapları için de aynısı geçerlidir: askıya alınan ya da rolü değişen yöneticinin oturumu kapanır,
 * böylece eski yetkiyle işlem yapamaz; yeniden girişte yeni rolüyle devam eder.
 */
public class SuspendedParentFilter extends OncePerRequestFilter {

    private final AccountActivityService activity;

    public SuspendedParentFilter(AccountActivityService activity) {
        this.activity = activity;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AppUser user && !Role.PARENT.equals(user.role())) {
            String current = activity.activeAdminRole(user.id());
            if (!user.role().equals(current)) {
                end(request);
                response.sendRedirect(request.getContextPath() + (current == null ? "/admin/login?suspended" : "/admin/login?roleChanged"));
                return;
            }
        }
        ParentSession session = parentSession(auth);
        if (session != null) {
            Integer current = activity.activeParentSession(session.parentId());
            if (current == null || current != session.version()) {
                end(request);
                if (request.getRequestURI().startsWith(request.getContextPath() + "/api/")) {
                    response.sendError(HttpStatus.UNAUTHORIZED.value(), current == null ? "Hesap askıya alındı" : "Oturum kapatıldı");
                } else {
                    response.sendRedirect(request.getContextPath() + (current == null ? "/login?suspended" : "/login?sessionEnded"));
                }
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private static void end(HttpServletRequest request) {
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

    private record ParentSession(long parentId, int version) {
    }

    private static ParentSession parentSession(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            return null;
        }
        Object principal = auth.getPrincipal();
        if (principal instanceof AppUser user && Role.PARENT.equals(user.role())) {
            return new ParentSession(user.id(), user.sessionVersion());
        }
        if (principal instanceof Jwt jwt && auth.getAuthorities().stream().anyMatch(a -> Role.PARENT.equals(a.getAuthority()))) {
            Number version = jwt.getClaim(JwtTokenProvider.SESSION_CLAIM);
            return new ParentSession(Long.parseLong(jwt.getSubject()), version == null ? 0 : version.intValue());
        }
        return null;
    }
}
