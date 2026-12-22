package org.microcore.genesis.lab;

/** Presentation of the persisted journal, never of the requested button action. */
enum OrderLabStatus {
    EMPTY("Тестовой заявки ещё нет.", true, false),
    WAITING("Тестовая заявка ждёт подтверждения мастера.", true, true),
    PREPARED("Учебная заявка сохранена на телефоне и ещё не отправлялась.", true, false),
    LOCAL("Заявка сохранена на телефоне. Linux ещё не подтвердил получение.", true, true,
        "Попытка передачи была. Linux ещё не подтвердил получение."),
    DELIVERED("Linux подтвердил получение. Решение мастера ещё не получено.", false, true),
    ACCEPTED("Тестовый мастер принял заявку. Подтверждение получено.", false, false),
    DECLINED("Тестовый мастер отклонил заявку. Решение сохранено.", false, false),
    MASTER_LOCAL_ACCEPTED("Решение сохранено у тестового мастера. Клиент ещё не получил его.", false, false),
    MASTER_LOCAL_DECLINED("Отказ сохранён у тестового мастера. Клиент ещё не получил его.", false, false),
    UNAVAILABLE("Статус тестовой заявки недоступен.", false, false);

    final String caption;
    final boolean canSend;
    final boolean canCheck;
    final String attemptCaption;

    OrderLabStatus(String caption, boolean canSend, boolean canCheck) {
        this(caption, canSend, canCheck, caption);
    }

    OrderLabStatus(String caption, boolean canSend, boolean canCheck, String attemptCaption) {
        this.caption = caption;
        this.attemptCaption = attemptCaption;
        this.canSend = canSend;
        this.canCheck = canCheck;
    }

    boolean showsAttempt() {
        return this == LOCAL || this == DELIVERED || isDecision();
    }

    boolean isDecision() { return this == ACCEPTED || this == DECLINED; }

    String homeCaption() {
        switch (this) {
            case WAITING: return "Подтверждение ещё не получено";
            case PREPARED: return "Готова к отправке · только на телефоне";
            case LOCAL: return "На телефоне · доставка не подтверждена";
            case DELIVERED: return "Доставлена на Linux · ждёт мастера";
            case ACCEPTED: return "Мастер подтвердил · сохранено на устройстве";
            case DECLINED: return "Мастер отклонил · сохранено на устройстве";
            default: return null;
        }
    }

    boolean localMasterCanAccept() { return this == WAITING || this == MASTER_LOCAL_ACCEPTED; }

    boolean localMasterCanDecline() { return this == WAITING || this == MASTER_LOCAL_DECLINED; }

    String localMasterCaption() {
        switch (this) {
            case EMPTY: return "В журнале мастера пока нет входящей заявки.";
            case WAITING: return "Входящая учебная заявка: диагностика автомобиля.";
            case ACCEPTED: return "Заявка принята. Клиент получил подтверждение.";
            case DECLINED: return "Заявка отклонена. Клиент получил отказ.";
            case MASTER_LOCAL_ACCEPTED:
            case MASTER_LOCAL_DECLINED: return caption;
            default: return "Не удалось прочитать журнал тестового мастера.";
        }
    }

    static final class TransferDetails {
        final OrderLabStatus status;
        final long attemptMs;
        final boolean receipt;

        private TransferDetails(OrderLabStatus status, long attemptMs, boolean receipt) {
            this.status = status;
            this.attemptMs = attemptMs;
            this.receipt = receipt;
        }

        static TransferDetails parse(String value) {
            if (value == null || value.length() > 80) return null;
            String[] parts = value.split("\\|", -1);
            if (parts.length != 3 || !parts[1].matches("[0-9]{1,19}")
                    || !("0".equals(parts[2]) || "1".equals(parts[2]))) return null;
            OrderLabStatus status = read(parts[0]);
            if (status != EMPTY && status != PREPARED && status != LOCAL
                    && status != DELIVERED && !status.isDecision()) return null;
            try {
                long attempt = Long.parseLong(parts[1]);
                boolean receipt = "1".equals(parts[2]);
                if ((status == EMPTY || status == PREPARED) && (attempt != 0 || receipt)) return null;
                if (status == LOCAL && receipt || status == DELIVERED && !receipt) return null;
                return new TransferDetails(status, attempt, receipt);
            } catch (NumberFormatException e) { return null; }
        }

        String receiptCaption() {
            return receipt ? "Квитанция Linux сохранена." : "Отдельная квитанция Linux не сохранена.";
        }

        String decisionCaption() {
            return status.isDecision() ? status.caption : "Решение мастера ещё не получено.";
        }
    }

    static OrderLabStatus read(String status) {
        if ("empty".equals(status)) return EMPTY;
        if ("waiting".equals(status)) return WAITING;
        if ("prepared".equals(status)) return PREPARED;
        if ("local".equals(status)) return LOCAL;
        if ("delivered".equals(status)) return DELIVERED;
        if ("accepted".equals(status)) return ACCEPTED;
        if ("declined".equals(status)) return DECLINED;
        if ("master_local_accepted".equals(status)) return MASTER_LOCAL_ACCEPTED;
        if ("master_local_declined".equals(status)) return MASTER_LOCAL_DECLINED;
        return UNAVAILABLE;
    }
}
