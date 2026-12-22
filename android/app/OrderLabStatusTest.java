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
        check(OrderLabStatus.read("local").canSend && OrderLabStatus.read("local").canCheck);
        check(!OrderLabStatus.read("delivered").canSend && OrderLabStatus.read("delivered").canCheck);
        check(!OrderLabStatus.read("local").homeCaption().equals(OrderLabStatus.read("delivered").homeCaption()));
        check(OrderLabStatus.read("delivered") != OrderLabStatus.ACCEPTED);
        check(OrderLabStatus.read("prepared").canSend && !OrderLabStatus.read("prepared").canCheck);
        check(OrderLabStatus.read("prepared").homeCaption().contains("только на телефоне"));
        check(!OrderLabStatus.PREPARED.showsAttempt() && !OrderLabStatus.EMPTY.showsAttempt());
        check(OrderLabStatus.LOCAL.showsAttempt() && OrderLabStatus.DELIVERED.showsAttempt());
        check(OrderLabStatus.LOCAL.attemptCaption.startsWith("Попытка передачи была"));
        check(OrderLabStatus.DELIVERED.attemptCaption.startsWith("Linux подтвердил"));
        check(OrderLabStatus.ACCEPTED.attemptCaption.startsWith("Тестовый мастер принял"));
        check(OrderLabStatus.read("declined") == OrderLabStatus.DECLINED);
        check(OrderLabStatus.DECLINED.isDecision() && OrderLabStatus.DECLINED.showsAttempt());
        check(!OrderLabStatus.DECLINED.canSend && !OrderLabStatus.DECLINED.canCheck);
        check(OrderLabStatus.DECLINED.homeCaption().contains("отклонил"));
        check(OrderLabStatus.EMPTY.localMasterCaption().contains("нет входящей"));
        check(OrderLabStatus.WAITING.localMasterCanAccept());
        check(!OrderLabStatus.UNAVAILABLE.localMasterCanAccept());
        check(!OrderLabStatus.ACCEPTED.localMasterCanAccept());
        check(!OrderLabStatus.LOCAL.localMasterCanAccept());
        OrderLabStatus masterOnly = OrderLabStatus.read("master_local_accepted");
        check(masterOnly == OrderLabStatus.MASTER_LOCAL_ACCEPTED && masterOnly.localMasterCanAccept());
        check(masterOnly.homeCaption() == null && masterOnly.localMasterCaption().contains("ещё не получил"));
        check(OrderLabStatus.WAITING.localMasterCanDecline());
        check(!masterOnly.localMasterCanDecline());
        OrderLabStatus localRefusal = OrderLabStatus.read("master_local_declined");
        check(localRefusal.localMasterCanDecline() && !localRefusal.localMasterCanAccept());
        check(localRefusal.homeCaption() == null && !localRefusal.isDecision());
        check(!OrderLabStatus.DECLINED.localMasterCanDecline());
        check(OrderLabStatus.DECLINED.localMasterCaption().contains("Клиент получил отказ"));
        OrderLabStatus.TransferDetails details = OrderLabStatus.TransferDetails.parse("accepted|3000|0");
        check(details != null && details.status == OrderLabStatus.ACCEPTED && !details.receipt);
        check(details.attemptMs == 3000);
        check(OrderLabStatus.TransferDetails.parse("delivered|3000|1").receipt);
        check(OrderLabStatus.TransferDetails.parse("empty|0|0") != null);
        check(OrderLabStatus.TransferDetails.parse("local|0|1") == null);
        check(OrderLabStatus.TransferDetails.parse("delivered|3|0") == null);
        check(OrderLabStatus.TransferDetails.parse("accepted|-1|0") == null);
        check(OrderLabStatus.TransferDetails.parse("accepted|9223372036854775808|0") == null);
        check(OrderLabStatus.TransferDetails.parse("accepted|3|0|extra") == null);
        check(OrderLabStatus.TransferDetails.parse("unknown|0|0") == null);
        System.out.println("OrderLabStatusTest passed");
    }

    private static void check(boolean result) {
        if (!result) throw new AssertionError("Unexpected order status");
    }
}
