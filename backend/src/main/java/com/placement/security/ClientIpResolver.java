package com.placement.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.util.regex.Pattern;

/**
 * Safely resolves the client IP address for rate limiting without blindly trusting
 * client-spoofed {@code X-Forwarded-For} headers.
 *
 * <p>When {@code app.security.trust-proxy-headers=false} (default for local/dev),
 * forwarded headers are ignored and {@code request.getRemoteAddr()} is returned directly.</p>
 *
 * <p>When {@code app.security.trust-proxy-headers=true} (e.g. Render reverse proxy in prod),
 * forwarded headers are inspected ONLY when the immediate peer {@code remoteAddr} is a
 * private/loopback/CGNAT proxy hop, and {@code X-Forwarded-For} is evaluated from right to left
 * so a client-prepended fake IP at the left cannot bypass rate limits.</p>
 */
@Component
public class ClientIpResolver {

    private static final Pattern IPV4_PATTERN = Pattern.compile("^(\\d{1,3}\\.){3}\\d{1,3}$");
    private static final Pattern IPV6_PATTERN = Pattern.compile("^[0-9a-fA-F:]+$");

    private final boolean trustProxyHeaders;

    public ClientIpResolver(@Value("${app.security.trust-proxy-headers:false}") boolean trustProxyHeaders) {
        this.trustProxyHeaders = trustProxyHeaders;
    }

    public String resolve(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String remoteAddr = normalizeIpLiteral(request.getRemoteAddr());
        if (!trustProxyHeaders || remoteAddr == null || !isTrustedProxyHop(remoteAddr)) {
            return remoteAddr != null ? remoteAddr : "unknown";
        }

        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            String[] parts = xff.split(",");
            for (int i = parts.length - 1; i >= 0; i--) {
                String candidate = normalizeIpLiteral(parts[i]);
                if (candidate == null) {
                    continue;
                }
                if (!isTrustedProxyHop(candidate)) {
                    return candidate;
                }
            }
            // If all hops are internal proxies, fall back to the rightmost valid hop if present
            for (int i = parts.length - 1; i >= 0; i--) {
                String candidate = normalizeIpLiteral(parts[i]);
                if (candidate != null) {
                    return candidate;
                }
            }
        }

        String realIp = normalizeIpLiteral(request.getHeader("X-Real-IP"));
        if (realIp != null) {
            return realIp;
        }

        return remoteAddr;
    }

    static String normalizeIpLiteral(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || trimmed.length() > 64) {
            return null;
        }
        // Strip bracketed IPv6 host:port if present, e.g. [::1]:1234
        if (trimmed.startsWith("[")) {
            int close = trimmed.indexOf(']');
            if (close > 1) {
                trimmed = trimmed.substring(1, close);
            }
        }
        // Reject non-IP literals (prevents DNS lookups via InetAddress)
        if (!IPV4_PATTERN.matcher(trimmed).matches() && !(trimmed.contains(":") && IPV6_PATTERN.matcher(trimmed).matches())) {
            return null;
        }
        try {
            InetAddress addr = InetAddress.getByName(trimmed);
            return addr.getHostAddress();
        } catch (Exception ex) {
            return null;
        }
    }

    private static boolean isTrustedProxyHop(String normalizedIp) {
        try {
            InetAddress addr = InetAddress.getByName(normalizedIp);
            if (addr.isLoopbackAddress() || addr.isSiteLocalAddress() || addr.isLinkLocalAddress()) {
                return true;
            }
            byte[] bytes = addr.getAddress();
            if (bytes.length == 4) {
                int b0 = bytes[0] & 0xFF;
                int b1 = bytes[1] & 0xFF;
                // 100.64.0.0/10 (RFC 6598 CGNAT / cloud load-balancer internal hops)
                if (b0 == 100 && b1 >= 64 && b1 <= 127) {
                    return true;
                }
            }
            return false;
        } catch (Exception ex) {
            return false;
        }
    }
}
