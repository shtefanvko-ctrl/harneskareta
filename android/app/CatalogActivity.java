package org.microcore.genesis.lab;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.DateFormat;
import java.util.Date;
import static org.microcore.genesis.lab.HomeStyle.*;

public final class CatalogActivity extends Activity {
    private static final String[] SECTIONS = {CatalogSnapshot.SERVICES, CatalogSnapshot.MASTERS, CatalogSnapshot.STATIONS};
    private static final String[] LABELS = {"Услуги", "Мастера", "Организации"};
    private CatalogStore store;
    private TextView status;
    private TextView refresh;
    private LinearLayout cards;
    private final TextView[] tabs = new TextView[SECTIONS.length];
    private int selected;
    private String query;
    private CatalogSnapshot cached;
    private boolean refreshing;
    private boolean refreshFailed;
    private ScrollView scroll;
    private int restoreScroll;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = CatalogStore.get(this);
        query = CatalogSnapshot.query(state == null ? getIntent().getStringExtra("catalog_query")
            : state.getString("catalog_query"));
        int requested = state == null ? getIntent().getIntExtra("catalog_section", 0) : state.getInt("catalog_tab");
        selected = Math.max(-1, Math.min(SECTIONS.length - 1, requested));
        getWindow().setStatusBarColor(BACK);
        getWindow().setNavigationBarColor(BACK);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setBackgroundColor(BACK);
        pad(body, 18, 12);

        add(body, sectionHeader(this, "Карета", "Гермес · Публичный каталог", this::finish), 0);
        restoreScroll = state == null ? -1 : state.getInt("catalog_scroll", -1);
        status = label(this, "Читаю сохранённый каталог…", 13, MUTED, false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(body, status, 10);
        if (!query.isEmpty()) {
            TextView filter = action("Поиск: " + query + "  ×", () -> {
                query = "";
                selected = 0;
                restoreScroll = 0;
                body.findViewById(33).setVisibility(View.GONE);
                paint();
            });
            filter.setId(33);
            filter.setContentDescription("Сбросить поиск: " + query);
            add(body, filter, 6);
        }
        refresh = action("Обновить каталог", () -> update(true));
        add(body, refresh, 6);

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < tabs.length; i++) {
            final int tab = i;
            tabs[i] = action(LABELS[i], () -> {
                selected = tab;
                restoreScroll = 0;
                paint();
            });
            tabs[i].setGravity(android.view.Gravity.CENTER);
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) cell.leftMargin = dp(this, 4);
            nav.addView(tabs[i], cell);
        }
        add(body, nav, 12);
        scroll = new ScrollView(this);
        cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(cards);
        body.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        body.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(dp(this, 18) + insets.getSystemWindowInsetLeft(),
                dp(this, 12) + insets.getSystemWindowInsetTop(),
                dp(this, 18) + insets.getSystemWindowInsetRight(),
                dp(this, 12) + insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(body);
        body.requestApplyInsets();
        store.read(CatalogStore.KARETA, value -> {
            if (isFinishing() || isDestroyed()) return;
            cached = value;
            update(false);
        });
        paint();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("catalog_tab", selected);
        state.putString("catalog_query", query);
        state.putInt("catalog_scroll", restoreScroll >= 0 ? restoreScroll : scroll.getScrollY());
        super.onSaveInstanceState(state);
    }

    private TextView action(String name, Runnable callback) {
        TextView view = label(this, name, 14, ACCENT, true);
        pad(view, 8, 8);
        view.setMinHeight(dp(this, 44));
        view.setGravity(android.view.Gravity.CENTER_VERTICAL);
        view.setFocusable(true);
        view.setOnClickListener(v -> callback.run());
        surface(view, PAPER, 12, BORDER, true);
        return view;
    }

    private void update(boolean force) {
        if (refreshing) return;
        refreshing = true;
        refreshFailed = false;
        paint();
        store.refreshKareta(force, success -> {
            if (isFinishing() || isDestroyed()) return;
            refreshing = false;
            refreshFailed = !success;
            if (!success) { paint(); return; }
            store.read(CatalogStore.KARETA, value -> {
                if (isFinishing() || isDestroyed()) return;
                if (value != null) cached = value;
                paint();
            });
        });
    }

    private void paint() {
        for (int i = 0; i < tabs.length; i++) {
            boolean active = i == selected;
            tabs[i].setSelected(active);
            surface(tabs[i], active ? TINT : PAPER, 12, active ? ACCENT : BORDER, true);
        }
        refresh.setEnabled(!refreshing);
        refresh.setText(refreshing ? "Проверка обновлений…" : "Обновить каталог");
        int previousY = scroll.getScrollY();
        cards.removeAllViews();
        if (cached == null) {
            status.setText(refreshFailed ? "Нет сохранённого каталога. Подключись к интернету и обнови."
                : "Первая загрузка каталога…");
            return;
        }
        status.setText((refreshFailed ? "Сеть недоступна или каталог не ответил. " : "")
            + (cached.freshAt(System.currentTimeMillis()) ? "Снимок от " : "Сохранённая версия от ")
            + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(new Date(cached.fetched)));
        int shown = 0;
        for (CatalogSnapshot.Card item : cached.cards) {
            if (selected >= 0 && !SECTIONS[selected].equals(item.section)) continue;
            if (!CatalogSnapshot.matches(item, query)) continue;
            shown++;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            pad(row, 14, 12);
            surface(row, PAPER, 14, BORDER, true);
            row.setFocusable(true);
            row.setContentDescription("Открыть карточку: " + item.title);
            row.setOnClickListener(view -> startActivity(new Intent(this, CatalogDetailActivity.class)
                .putExtra("section", item.section).putExtra("card_id", item.id)));
            add(row, label(this, item.title, 16, INK, true), 0);
            if (!item.detail.isEmpty()) add(row, label(this, item.detail, 14, MUTED, false), 3);
            add(row, label(this, "Открыть карточку  ›", 13, ACCENT, true), 6);
            add(cards, row, 8);
        }
        if (shown == 0) add(cards, label(this, query.isEmpty() ? "В сохранённой подборке пока нет карточек."
            : "В сохранённой подборке совпадений нет.", 14, MUTED, false), 16);
        int y = restoreScroll >= 0 ? restoreScroll : previousY;
        restoreScroll = -1;
        scroll.post(() -> scroll.scrollTo(0, y));
    }
}
