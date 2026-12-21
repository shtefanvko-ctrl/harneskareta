package org.microcore.genesis.lab;

final class CatalogRefreshStateTest {
    public static void main(String[] args) {
        for (CatalogRefreshState state : CatalogRefreshState.values()) {
            check(!state.repeatForManualRequest(false));
            check(state.repeatForManualRequest(true) == (state == CatalogRefreshState.CACHE_ONLY));
        }
        check(CatalogRefreshState.CACHE_ONLY.label(true, "14:00").equals("Сохранённая версия от 14:00."));
        check(CatalogRefreshState.FAILED.label(true, "14:00").contains("Сохранённая версия от 14:00"));
        check(CatalogRefreshState.FAILED.label(false, null).contains("Каталог ещё не загружен"));
        check(CatalogRefreshState.UPDATED.label(true, "14:10").startsWith("Каталог обновлён: 14:10"));
        check(!CatalogRefreshState.FAILED.label(true, null).contains("1970"));
        System.out.println("CatalogRefreshStateTest passed");
    }

    private static void check(boolean result) {
        if (!result) throw new AssertionError("Unexpected catalogue refresh state");
    }
}
