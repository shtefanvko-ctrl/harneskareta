package org.microcore.genesis.lab;

/** What this attempt actually did, independent of the stored snapshot's age. */
enum CatalogRefreshState {
    CACHE_ONLY, UPDATED, FAILED;

    // A manual request can share a real fetch, but not a freshness check
    // which never called the server.
    boolean repeatForManualRequest(boolean manualWaiting) {
        return this == CACHE_ONLY && manualWaiting;
    }

    String label(boolean hasSnapshot, String stamp) {
        if (!hasSnapshot) return "Каталог ещё не загружен. Нажми «Обновить каталог».";
        String date = stamp == null ? "" : " от " + stamp;
        if (this == UPDATED) return "Каталог обновлён" + (stamp == null ? "." : ": " + stamp);
        if (this == FAILED) return "Не удалось обновить. Сохранённая версия" + date + ".";
        return "Сохранённая версия" + date + ".";
    }
}
