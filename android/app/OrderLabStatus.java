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

    static OrderLabStatus read(String status) {
        if ("empty".equals(status)) return EMPTY;
        if ("waiting".equals(status)) return WAITING;
        if ("prepared".equals(status)) return PREPARED;
        if ("local".equals(status)) return LOCAL;
        if ("delivered".equals(status)) return DELIVERED;
        if ("accepted".equals(status)) return ACCEPTED;
        if ("declined".equals(status)) return DECLINED;
        return UNAVAILABLE;
    }
}
