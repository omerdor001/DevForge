package com.devforge.common.security;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Resolves the caller IP. Behind a reverse proxy, enable {@code server.forward-headers-strategy}
 * so that {@link HttpServletRequest#getRemoteAddr()} reflects the trusted forwarded address; raw
 * {@code X-Forwarded-For} values are never trusted here.
 */
public final class ClientIp {

    private ClientIp() {
    }

    public static String of(HttpServletRequest request) {
        String ip = request.getRemoteAddr();
        return ip == null ? "unknown" : ip;
    }
}
