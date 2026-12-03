package ru.sklad.app.config;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import ru.sklad.app.util.SecurityUtils;

public class AccessRevisionFilter extends org.springframework.web.filter.OncePerRequestFilter {
    private final SecurityUtils security;
    public AccessRevisionFilter(SecurityUtils security) { this.security = security; }
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            security.getCurrentUser();
            var session = request.getSession(false);
            if (session != null && session.getAttribute("ORIGINAL_USER") instanceof org.springframework.security.core.Authentication original)
                security.validate(original);
        } catch (RuntimeException denied) {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
            var session = request.getSession(false);
            if (session != null) session.invalidate();
            response.setStatus(401); return;
        }
        chain.doFilter(request, response);
    }
}
