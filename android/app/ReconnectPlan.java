package org.microcore.genesis.lab;

/** Foreground, single-peer lab retry schedule. No Android or networking dependency. */
final class ReconnectPlan {
    private int failures;

    long after(boolean confirmed) {
        if (confirmed) {
            reset();
            return 30_000;
        }
        int shift = Math.min(failures, 4);
        failures = Math.min(failures + 1, 4);
        return Math.min(30_000, 2_000L << shift);
    }

    void reset() { failures = 0; }

    /** A successful test pull is historical evidence, not a live session. */
    static boolean validEvidence(String peer, String local, String recordedPeer, String recordedLocal,
                                 String recordedRoute, long timeMs) {
        return peer != null && local != null && local.matches("[0-9a-fA-F]{64}")
            && peer.equals(recordedPeer) && local.equals(recordedLocal)
            && recordedRoute != null && validPeer(peer, recordedRoute) && timeMs > 0;
    }

    static boolean validPeer(String id, String address) {
        if (!id.matches("[0-9a-fA-F]{64}")) return false;
        if (!address.matches("(0|[1-9][0-9]{0,2})(\\.(0|[1-9][0-9]{0,2})){3}:[1-9][0-9]{0,4}")) {
            return false;
        }
        String[] fields = address.split("[.:]");
        int a = Integer.parseInt(fields[0]);
        int b = Integer.parseInt(fields[1]);
        int c = Integer.parseInt(fields[2]);
        int d = Integer.parseInt(fields[3]);
        int port = Integer.parseInt(fields[4]);
        return (a == 10 || a == 172 && b >= 16 && b <= 31 || a == 192 && b == 168)
            && b <= 255 && c <= 255 && d < 255 && port <= 65535;
    }
}
