package com.trustvault.common;

import com.trustvault.config.TrustVaultProperties;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.stereotype.Component;

/**
 * Finds the caller's IP for rate limiting and logs.
 *
 * <p>X-Forwarded-For is attacker-controlled except for the entries our own proxies append.
 * With N trusted proxies in front of the app (in the cloud: one Caddy reverse proxy, so N = 1),
 * the client is the N-th entry from the right. With N = 0 (local development) the header
 * is ignored entirely.
 */
@Component
public class ClientIpResolver {

    private final int trustedProxyHops;

    public ClientIpResolver(TrustVaultProperties properties) {
        this.trustedProxyHops = properties.security().trustedProxyHops();
    }

    public String resolve(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        if (trustedProxyHops <= 0) {
            return remote;
        }
        String header = request.getHeader("X-Forwarded-For");
        if (header == null || header.isBlank()) {
            return remote;
        }
        String[] entries = header.split(",");
        int index = Math.max(0, entries.length - trustedProxyHops);
        String candidate = entries[index].strip();
        return candidate.isEmpty() || candidate.length() > 64 ? remote : candidate;
    }
}
