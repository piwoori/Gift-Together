package com.gifttogether.auth.limit;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.HashSet;
import java.util.Set;

@Component
public final class AuthRequestSource {
    private static final String HEADER = "X-Gift-Together-Client-IP";
    private final String mode;
    private final Set<String> trustedPeers = new HashSet<>();

    AuthRequestSource(@Value("${auth.source.mode:}") String mode,
                      @Value("${auth.source.trusted-peers:}") String trustedPeers,
                      @Value("${server.forward-headers-strategy:none}") String forwarding) {
        this.mode = mode;
        if (!"none".equalsIgnoreCase(forwarding)
                || !Set.of("", "direct", "proxy").contains(mode)) {
            throw new IllegalArgumentException("Invalid auth source configuration");
        }
        if (!trustedPeers.isBlank()) {
            for (String peer : trustedPeers.split(",", -1)) {
                String address = canonicalAddress(peer.strip());
                if (address == null) {
                    throw new IllegalArgumentException("Invalid auth proxy peer");
                }
                this.trustedPeers.add(address);
            }
        }
        if ("proxy".equals(mode) && this.trustedPeers.isEmpty()) {
            throw new IllegalArgumentException("Auth proxy mode requires trusted peers");
        }
    }

    String resolve(HttpServletRequest request) {
        String peer = canonicalAddress(request.getRemoteAddr());
        if ("direct".equals(mode) && peer != null) {
            return peer;
        }
        if ("proxy".equals(mode) && trustedPeers.contains(peer)) {
            var values = request.getHeaders(HEADER);
            if (values.hasMoreElements()) {
                String client = canonicalAddress(values.nextElement());
                if (client != null && !values.hasMoreElements()) {
                    return client;
                }
            }
        }
        throw new UnverifiedSource();
    }

    private static String canonicalAddress(String value) {
        if (value == null || value.length() > 45) {
            return null;
        }
        if (value.indexOf(':') >= 0) {
            if (!value.matches("[0-9A-Fa-f:.]+")) {
                return null;
            }
        } else {
            if (!value.matches("(0|[1-9][0-9]{0,2})(\\.(0|[1-9][0-9]{0,2})){3}")) {
                return null;
            }
            for (String octet : value.split("\\.")) {
                if (Integer.parseInt(octet) > 255) {
                    return null;
                }
            }
            return value;
        }
        try {
            return InetAddress.getByName(value).getHostAddress();
        } catch (UnknownHostException e) {
            return null;
        }
    }

    public static final class UnverifiedSource extends RuntimeException {
    }
}
