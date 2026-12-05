package com.placement.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientIpResolverTest {

    @Test
    void ignoresSpoofedXForwardedForWhenProxyHeadersNotTrusted() {
        ClientIpResolver resolver = new ClientIpResolver(false);
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("198.51.100.10");
        req.addHeader("X-Forwarded-For", "1.2.3.4");

        assertEquals("198.51.100.10", resolver.resolve(req));
    }

    @Test
    void takesRightmostUntrustedClientIpWhenBehindTrustedProxy() {
        ClientIpResolver resolver = new ClientIpResolver(true);
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("10.0.1.5");
        // Leftmost entry spoofed by attacker ("9.9.9.9"), Render proxy appended real client ("203.0.113.45")
        req.addHeader("X-Forwarded-For", "9.9.9.9, 203.0.113.45, 100.64.0.1");

        assertEquals("203.0.113.45", resolver.resolve(req));
    }

    @Test
    void ignoresSpoofedHeadersIfDirectPeerIsPublicIp() {
        ClientIpResolver resolver = new ClientIpResolver(true);
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("198.51.100.99");
        req.addHeader("X-Forwarded-For", "1.1.1.1");

        assertEquals("198.51.100.99", resolver.resolve(req));
    }
}
