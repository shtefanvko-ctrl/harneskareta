package org.microcore.genesis.lab;

final class PlatformPolicyTest {
    public static void main(String[] args) {
        String origin = "kareta.kz";
        if (!"https://kareta.kz/#v3/community-feed".equals(PlatformPolicy.entry(origin, "community"))
            || !"https://other.kz/".equals(PlatformPolicy.entry("other.kz", "community"))
            || !"https://kareta.kz/".equals(PlatformPolicy.entry(origin, "https://other.kz/"))) {
            throw new AssertionError("Only the fixed public community entry is supported");
        }
        for (String safe : new String[]{"https://kareta.kz/", "https://KARETA.KZ:443/orders?tab=1#top"}) {
            if (!PlatformPolicy.allowed(origin, safe)) throw new AssertionError("blocked " + safe);
        }
        for (String blocked : new String[]{"http://kareta.kz/", "https://kareta.kz:8443/",
                "https://kareta.kz.evil.test/", "https://outside.kz/", "https://kareta.kz@outside.kz/",
                "https://other@kareta.kz/", "https://127.0.0.1/", "https://[::1]/",
                "file:///data/local/private", "content://org.microcore.genesis.lab/",
                "javascript:1", "intent://kareta.kz/#Intent;end", "https://kareta.kz./"}) {
            if (PlatformPolicy.allowed(origin, blocked)) throw new AssertionError("opened " + blocked);
        }
        if (!"outside.kz".equals(PlatformPolicy.host("https://outside.kz/about"))) {
            throw new AssertionError("valid target not recognized for blocked navigation notice");
        }
    }
}
