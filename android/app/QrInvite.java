package org.microcore.genesis.lab;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class QrInvite {
    private static final Pattern LAN = Pattern.compile("microcore://lan/v1/([0-9a-fA-F]{64})\\?route=([0-9.:]{1,21})");
    private static final Pattern PAIR = Pattern.compile("microcore://pair/v1/([0-9a-fA-F]{64})\\?route=([0-9.:]{1,21})&token=([0-9a-fA-F]{64})");
    private static final Pattern SITE = Pattern.compile(
        "https://([a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?"
        + "(?:\\.[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*\\.[a-zA-Z]{2,63})/?");
    final String domain;
    final String peer;
    final String route;
    final String token;

    private QrInvite(String domain, String peer, String route, String token) {
        this.domain = domain;
        this.peer = peer;
        this.route = route;
        this.token = token;
    }

    /** A site QR never initiates server pairing and a server QR never adds a domain. */
    boolean acceptsPurpose(boolean server){return server?domain==null&&peer!=null&&route!=null:domain!=null&&peer==null&&route==null&&token==null;}

    static QrInvite parse(String raw) {
        if (raw == null || raw.length() > 263) return null;
        Matcher pair = PAIR.matcher(raw);
        if (pair.matches() && ReconnectPlan.validPeer(pair.group(1), pair.group(2))) {
            return new QrInvite(null, pair.group(1).toLowerCase(Locale.ROOT), pair.group(2), pair.group(3));
        }
        Matcher link = LAN.matcher(raw);
        if (link.matches() && ReconnectPlan.validPeer(link.group(1), link.group(2))) {
            return new QrInvite(null, link.group(1).toLowerCase(Locale.ROOT), link.group(2), null);
        }
        Matcher web = SITE.matcher(raw);
        if (!web.matches()) return null;
        String name = web.group(1).toLowerCase(Locale.ROOT);
        if (name.length() > 253 || name.endsWith(".localhost") || name.endsWith(".local")) return null;
        for (String label : name.split("\\.")) if (label.startsWith("xn--")) return null;
        return new QrInvite(name, null, null, null);
    }
}
