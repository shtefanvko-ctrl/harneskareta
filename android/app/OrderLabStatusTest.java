package org.microcore.genesis.lab;

final class OrderLabStatusTest {
    public static void main(String[] args) {
        check(OrderLabStatus.read("accepted") == OrderLabStatus.ACCEPTED);
        check(!OrderLabStatus.read("accepted").canSend);
        check(OrderLabStatus.read("waiting").canSend && OrderLabStatus.read("waiting").canCheck);
        check(OrderLabStatus.read("empty").canSend && !OrderLabStatus.read("empty").canCheck);
        check(OrderLabStatus.read(null) == OrderLabStatus.UNAVAILABLE);
        check(!OrderLabStatus.read("sent").canSend && !OrderLabStatus.read("sent").canCheck);
        check(OrderLabStatus.read("accepted").homeCaption().startsWith("Мастер подтвердил"));
        check(OrderLabStatus.read("waiting").homeCaption().equals("Подтверждение ещё не получено"));
        check(OrderLabStatus.read("empty").homeCaption() == null);
        check(OrderLabStatus.read("sent").homeCaption() == null);
        check(OrderLabStatus.read(null).homeCaption() == null);
        System.out.println("OrderLabStatusTest passed");
    }

    private static void check(boolean result) {
        if (!result) throw new AssertionError("Unexpected order status");
    }
}
