package com.gifttogether.auth.limit;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.*;

class AuthRequestSourceTest {
    @Test
    void directIgnoresHeadersAndNormalizesMappedIpv4() {
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("::ffff:192.0.2.4");
        request.addHeader("X-Gift-Together-Client-IP", "192.0.2.8");
        assertEquals("192.0.2.4", new AuthRequestSource("direct", "", "none").resolve(request));
    }

    @Test
    void proxyRequiresApprovedPeerAndExactlyOneLiteralAddress() {
        var resolver = new AuthRequestSource("proxy", "127.0.0.1", "none");
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "192.0.2.7");
        assertThrows(AuthRequestSource.UnverifiedSource.class, () -> resolver.resolve(request));
        for (String invalid : new String[]{"192.0.2.7, 192.0.2.8", "localhost", "999.0.0.1", "fe80::1%en0"}) {
            request.removeHeader("X-Gift-Together-Client-IP");
            request.addHeader("X-Gift-Together-Client-IP", invalid);
            assertThrows(AuthRequestSource.UnverifiedSource.class, () -> resolver.resolve(request));
        }
        request.removeHeader("X-Gift-Together-Client-IP");
        request.addHeader("X-Gift-Together-Client-IP", "2001:db8::1");
        assertEquals("2001:db8:0:0:0:0:0:1", resolver.resolve(request));
        request.setRemoteAddr("127.0.0.2");
        assertThrows(AuthRequestSource.UnverifiedSource.class, () -> resolver.resolve(request));
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Gift-Together-Client-IP", "192.0.2.8");
        assertThrows(AuthRequestSource.UnverifiedSource.class, () -> resolver.resolve(request));
    }

    @Test
    void rejectsUnsafeOrMissingConfiguration() {
        assertThrows(IllegalArgumentException.class, () -> new AuthRequestSource("proxy", "", "none"));
        assertThrows(IllegalArgumentException.class, () -> new AuthRequestSource("direct", "", "native"));
        assertThrows(AuthRequestSource.UnverifiedSource.class,
                () -> new AuthRequestSource("", "", "none").resolve(new MockHttpServletRequest()));
    }
}
