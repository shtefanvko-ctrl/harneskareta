package org.microcore.genesis.lab;

final class OrderLabStatusTest {
    public static void main(String[] args) {
        check(OrderLabStatus.read("accepted") == OrderLabStatus.ACCEPTED);
        check(!OrderLabStatus.read("accepted").canSend);
        check(OrderLabStatus.read("waiting").canSend && OrderLabStatus.read("waiting").canCheck);
        check(OrderLabStatus.read("empty").canSend && !OrderLabStatus.read("empty").canCheck);
        check(OrderLabStatus.read(null) == OrderLabStatus.UNAVAILABLE);
        check(!OrderLabStatus.read("sent").canSend && !OrderLabStatus.read("sent").canCheck);
        System.out.println("OrderLabStatusTest passed");
    }

    private static void check(boolean result) {
        if (!result) throw new AssertionError("Unexpected order status");
    }
}
