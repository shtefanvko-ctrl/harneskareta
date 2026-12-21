package org.microcore.genesis.lab;

import java.net.URI;
import java.util.Locale;

final class PlatformPolicy {
    static String host(String url) {
        if (url == null || url.length() > 4096 || url.indexOf('\\') >= 0) return null;
        try {
            URI uri = URI.create(url);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                    || uri.getRawUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443)) {
                return null;
            }
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            QrInvite site = QrInvite.parse("https://" + host);
            return site == null ? null : site.domain;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    static String entry(String host, String section) {
        return "https://" + host + "/" + ("kareta.kz".equals(host) && "community".equals(section)
            ? "#v3/community-feed" : "");
    }

    static boolean allowed(String currentHost, String target) {
        return currentHost != null && currentHost.equals(host(target));
    }
}
