
package com.backend.Sstorage.security.jwt;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            UserDetailsService userDetailsService) {

        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        String header = request.getHeader("Authorization");

        if (header == null || header.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        if (!header.startsWith("Bearer ")) {
            reject(
                    response,
                    "INVALID_AUTHORIZATION_HEADER",
                    "Định dạng Authorization không hợp lệ."
            );
            return;
        }

        String token = header.substring(7).trim();

        if (token.isEmpty()) {
            reject(
                    response,
                    "EMPTY_ACCESS_TOKEN",
                    "Access token không được để trống."
            );
            return;
        }

        try {
            String username = jwtService.extractUsername(token);

            if (username == null || username.isBlank()) {
                reject(
                        response,
                        "JWT_SUBJECT_MISSING",
                        "Token không chứa thông tin tài khoản."
                );
                return;
            }

            if (SecurityContextHolder.getContext()
                    .getAuthentication() == null) {

                UserDetails user = userDetailsService
                        .loadUserByUsername(username);

                if (!user.isEnabled()) {
                    LOGGER.warn(
                            "JWT rejected: account is not enabled."
                    );

                    reject(
                            response,
                            "ACCOUNT_DISABLED",
                            "Tài khoản đã bị khóa hoặc vô hiệu hóa."
                    );
                    return;
                }

                if (!jwtService.isTokenValid(token, user)) {
                    LOGGER.warn(
                            "JWT rejected: token does not match current user."
                    );

                    reject(
                            response,
                            "JWT_USER_MISMATCH",
                            "Token không khớp với tài khoản hiện tại. Vui lòng đăng nhập lại."
                    );
                    return;
                }

                var authentication =
                        new UsernamePasswordAuthenticationToken(
                                user,
                                null,
                                user.getAuthorities()
                        );

                authentication.setDetails(
                        new WebAuthenticationDetailsSource()
                                .buildDetails(request)
                );

                SecurityContextHolder.getContext()
                        .setAuthentication(authentication);
            }

        } catch (UsernameNotFoundException exception) {
            LOGGER.warn(
                    "JWT rejected: account associated with token was not found."
            );

            reject(
                    response,
                    "JWT_USER_NOT_FOUND",
                    "Không tìm thấy tài khoản tương ứng với token."
            );
            return;

        } catch (JwtException | IllegalArgumentException exception) {
            LOGGER.warn(
                    "JWT rejected: token is invalid or expired."
            );

            reject(
                    response,
                    "INVALID_OR_EXPIRED_TOKEN",
                    "Token không hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại."
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    private void reject(
            HttpServletResponse response,
            String errorCode,
            String message) throws IOException {

        SecurityContextHolder.clearContext();

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");

        response.getWriter().write(
                "{\"errorCode\":\"" + errorCode +
                        "\",\"message\":\"" + message + "\"}"
        );
    }
}
