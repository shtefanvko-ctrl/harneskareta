package org.microcore.genesis.lab;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class QrInvite {
    private static final Pattern LAN = Pattern.compile("microcore://lan/v1/([0-9a-fA-F]{64})\\?route=([0-9.:]{1,21})");
    private static final Pattern SITE = Pattern.compile(
        "https://([a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?"
        + "(?:\\.[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*\\.[a-zA-Z]{2,63})/?");
    final String domain;
    final String peer;
    final String route;

    private QrInvite(String domain, String peer, String route) {
        this.domain = domain;
        this.peer = peer;
        this.route = route;
    }

    static QrInvite parse(String raw) {
        if (raw == null || raw.length() > 263) return null;
        Matcher link = LAN.matcher(raw);
        if (link.matches() && ReconnectPlan.validPeer(link.group(1), link.group(2))) {
            return new QrInvite(null, link.group(1).toLowerCase(Locale.ROOT), link.group(2));
        }
        Matcher web = SITE.matcher(raw);
        if (!web.matches()) return null;
        String name = web.group(1).toLowerCase(Locale.ROOT);
        if (name.length() > 253 || name.endsWith(".localhost") || name.endsWith(".local")) return null;
        for (String label : name.split("\\.")) if (label.startsWith("xn--")) return null;
        return new QrInvite(name, null, null);
    }
}
