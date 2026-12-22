package org.microcore.genesis.lab;

final class ReconnectPlanTest {
    public static void main(String[] args) {
        ReconnectPlan plan = new ReconnectPlan();
        for (int delay : new int[]{2000, 4000, 8000, 16000, 30000, 30000}) {
            if (plan.after(false) != delay) throw new AssertionError("retry pacing");
        }
        if (plan.after(true) != 30000 || plan.after(false) != 2000) {
            throw new AssertionError("recovery resets pacing");
        }
        String id = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        if (!ReconnectPlan.validPeer(id, "192.168.1.5:9933")) throw new AssertionError("valid route");
        for (String bad : new String[]{"100.70.222.56:9933", "8.8.8.8:443", "172.32.1.1:9933",
                "10.999.0.1:1", "10.1.1.1:65536", "10.1.1.255:443", "example.test:1", "10.1.1.1:0"}) {
            if (ReconnectPlan.validPeer(id, bad)) throw new AssertionError(bad);
        }
        if (ReconnectPlan.validPeer("not a key", "192.168.1.5:9933")) throw new AssertionError("bad ID");
        String local = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        if (!ReconnectPlan.validEvidence(id, local, id, local, "192.168.1.5:9933", 123))
            throw new AssertionError("persisted evidence");
        if (ReconnectPlan.validEvidence(id, local, local, local, "192.168.1.5:9933", 123)
                || ReconnectPlan.validEvidence(id, local, id, id, "192.168.1.5:9933", 123)
                || ReconnectPlan.validEvidence(id, local, id, local, "192.168.1.5:9933", 0)
                || ReconnectPlan.validEvidence(id, local, id, local, "bad", 123)
                || ReconnectPlan.validEvidence(null, local, id, local, "192.168.1.5:9933", 123))
            throw new AssertionError("unrelated or invalid evidence");
    }
}
