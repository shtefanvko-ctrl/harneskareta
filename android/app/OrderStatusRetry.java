package org.microcore.genesis.lab;

/** Foreground-only budget for pulling an acknowledgment; never sends a request. */
final class OrderStatusRetry {
    static final int PULL_ACK = 2;
    private static final int[] DELAYS_MS = {2500, 6000, 12000};
    private int index;
    private boolean armed;

    void reset() {
        index = 0;
        armed = false;
    }

    void userAction(int command) {
        reset();
        // Only an explicit send or ACK check can arm follow-up network reads.
        armed = command == 1 || command == PULL_ACK;
    }

    int takeDelay(boolean visible, boolean pairedLan, OrderLabStatus saved) {
        if (!armed || !visible || !pairedLan || !saved.canCheck || index >= DELAYS_MS.length) return -1;
        return DELAYS_MS[index++];
    }
}
