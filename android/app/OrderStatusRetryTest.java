package org.microcore.genesis.lab;

final class OrderStatusRetryTest {
    public static void main(String[] args) {
        OrderStatusRetry retry = new OrderStatusRetry();
        check(retry.takeDelay(true, true, OrderLabStatus.LOCAL) == -1);
        check(retry.takeDelay(true, true, OrderLabStatus.DELIVERED) == -1);
        retry.userAction(0);
        check(retry.takeDelay(true, true, OrderLabStatus.DELIVERED) == -1);
        retry.userAction(1);
        check(retry.takeDelay(false, true, OrderLabStatus.WAITING) == -1);
        check(retry.takeDelay(true, false, OrderLabStatus.WAITING) == -1);
        check(retry.takeDelay(true, true, OrderLabStatus.EMPTY) == -1);
        check(retry.takeDelay(true, true, OrderLabStatus.UNAVAILABLE) == -1);
        check(retry.takeDelay(true, true, OrderLabStatus.WAITING) == 2500);
        check(retry.takeDelay(true, true, OrderLabStatus.WAITING) == 6000);
        check(retry.takeDelay(true, true, OrderLabStatus.ACCEPTED) == -1);
        check(retry.takeDelay(true, true, OrderLabStatus.WAITING) == 12000);
        check(retry.takeDelay(true, true, OrderLabStatus.WAITING) == -1);
        retry.reset();
        check(retry.takeDelay(true, true, OrderLabStatus.WAITING) == -1);
        retry.userAction(OrderStatusRetry.PULL_ACK);
        check(retry.takeDelay(true, true, OrderLabStatus.WAITING) == 2500);
        check(OrderStatusRetry.PULL_ACK == 2);
        retry.userAction(2);
        check(retry.takeDelay(true, true, OrderLabStatus.LOCAL) == 2500);
        check(retry.takeDelay(true, true, OrderLabStatus.DELIVERED) == 6000);
        check(retry.takeDelay(true, true, OrderLabStatus.PREPARED) == -1);
        retry.userAction(0);
        check(retry.takeDelay(true, true, OrderLabStatus.DELIVERED) == -1);
        retry.userAction(3);
        check(retry.takeDelay(true, true, OrderLabStatus.DELIVERED) == -1);
        retry.userAction(4);
        check(retry.takeDelay(true, true, OrderLabStatus.DELIVERED) == -1);
        System.out.println("OrderStatusRetryTest passed");
    }

    private static void check(boolean result) {
        if (!result) throw new AssertionError("Unexpected acknowledgment retry");
    }
}
