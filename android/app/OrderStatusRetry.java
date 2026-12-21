package org.microcore.genesis.lab;

/** Foreground-only budget for pulling an acknowledgment; never sends a request. */
final class OrderStatusRetry {
    static final int PULL_ACK = 2;
    private static final int[] DELAYS_MS = {2500, 6000, 12000};
    private int index;

    void reset() { index = 0; }

    int takeDelay(boolean visible, boolean pairedLan, OrderLabStatus saved) {
        if (!visible || !pairedLan || saved != OrderLabStatus.WAITING || index >= DELAYS_MS.length) return -1;
        return DELAYS_MS[index++];
    }
}
