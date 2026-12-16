package com.grivetyglobals.invoiceiq.security;

import com.grivetyglobals.invoiceiq.config.RequestLoggingFilter;
import com.grivetyglobals.invoiceiq.entity.User;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * AUD-005 & AUD-008:
 * Extracts JWT from Authorization Bearer header or HttpOnly access_token cookie.
 * Populates actorId and tenantId in MDC for downstream Log4j2 tracing.
 */
@Component
@RequiredArgsConstructor
public class JwtFilter extends OncePerRequestFilter {

    private static final Logger log = LogManager.getLogger(JwtFilter.class);

    private final JwtUtil jwtUtil;
    private final UserDetailsServiceImpl userDetailsService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        final String authorizationHeader = request.getHeader("Authorization");
        String username = null;
        String jwt = null;
        String tokenSource = "none";

        if (authorizationHeader != null && authorizationHeader.startsWith("Bearer ")) {
            jwt = authorizationHeader.substring(7);
            tokenSource = "header";
        } else if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if ("access_token".equals(cookie.getName())) {
                    jwt = cookie.getValue();
                    tokenSource = "cookie";
                    break;
                }
            }
        }

        if (jwt != null && !jwt.isBlank()) {
            try {
                username = jwtUtil.extractUsername(jwt);
            } catch (Exception ex) {
                log.warn("jwt_parse_failed source={} uri={} reason={}",
                        tokenSource, request.getRequestURI(), ex.getClass().getSimpleName());
            }
        }

        if (username != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                UserDetails userDetails = this.userDetailsService.loadUserByUsername(username);
                if (jwtUtil.validateToken(jwt, userDetails)) {
                    UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                            userDetails, null, userDetails.getAuthorities());
                    authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authToken);

                    if (userDetails instanceof User user) {
                        if (user.getId() != null) {
                            MDC.put(RequestLoggingFilter.MDC_ACTOR_KEY, user.getId().toString());
                        }
                        if (user.getOrganization() != null && user.getOrganization().getId() != null) {
                            MDC.put(RequestLoggingFilter.MDC_TENANT_KEY, user.getOrganization().getId().toString());
                        }
                    }
                    log.debug("jwt_authenticated source={} uri={}", tokenSource, request.getRequestURI());
                } else {
                    log.warn("jwt_validation_failed source={} uri={}", tokenSource, request.getRequestURI());
                }
            } catch (Exception ex) {
                log.warn("jwt_user_load_failed source={} uri={} reason={}",
                        tokenSource, request.getRequestURI(), ex.getClass().getSimpleName());
            }
        }
        filterChain.doFilter(request, response);
    }
}
