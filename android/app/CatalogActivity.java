package org.microcore.genesis.lab;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import java.util.List;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.DateFormat;
import java.util.Date;
import static org.microcore.genesis.lab.HomeStyle.*;

public final class CatalogActivity extends ThemedActivity {
    private static final String[] SECTIONS = {CatalogSnapshot.SERVICES, CatalogSnapshot.MASTERS, CatalogSnapshot.STATIONS};
    private static final String[] LABELS = {"Услуги", "Мастера", "Организации"};
    private CatalogStore store;
    private TextView status;
    private TextView refresh;
    private TextView allTab;
    private TextView clear;
    private EditText filter;
    private LinearLayout cards;
    private final TextView[] tabs = new TextView[SECTIONS.length];
    private int selected;
    private String query;
    private CatalogSnapshot cached;
    private boolean refreshing;
    private boolean readingCache = true;
    private CatalogRefreshState outcome = CatalogRefreshState.CACHE_ONLY;
    private ScrollView scroll;
    private int restoreScroll;
    private int paintGeneration;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = CatalogStore.get(this);
        query = CatalogSnapshot.query(state == null ? getIntent().getStringExtra("catalog_query")
            : state.getString("catalog_query"));
        int requested = state == null ? getIntent().getIntExtra("catalog_section", 0) : state.getInt("catalog_tab");
        selected = Math.max(-1, Math.min(SECTIONS.length - 1, requested));
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
            | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setClipChildren(false);body.setClipToPadding(false);
        body.setBackgroundColor(ThemeStore.background(body.getContext(),BACK));
        body.setFocusableInTouchMode(true);
        pad(body, 16, 12);

        add(body, sectionHeader(this, "Каталог Кареты", "Услуги, мастера и организации", this::finish), 0);
        restoreScroll = state == null ? -1 : state.getInt("catalog_scroll", -1);
        status = label(this, "Читаю сохранённый каталог…", 13, MUTED, false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout search = new LinearLayout(this);
        search.setGravity(Gravity.CENTER_VERTICAL);
        pad(search, 12, 0);
        DashboardSurface.card(search,24,false);
        search.addView(new HomeStyle.Icon(this, "search", MUTED), new LinearLayout.LayoutParams(dp(this,24),dp(this,24)));
        filter = new EditText(this);
        filter.setHint("Услуга, мастер, город");
        filter.setContentDescription("Поиск по сохранённому каталогу");
        filter.setSingleLine(true);
        filter.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        filter.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        filter.setFilters(new InputFilter[] {new InputFilter.LengthFilter(120)});
        filter.setTextSize(15);
        filter.setTextColor(ThemeStore.foreground(filter.getContext(),INK));
        filter.setHintTextColor(ThemeStore.foreground(filter.getContext(),MUTED));
        filter.setText(query);
        filter.setSelection(filter.length());
        pad(filter, 8, 8);
        filter.setMinHeight(dp(this, 52));
        filter.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        search.addView(filter, new LinearLayout.LayoutParams(0, -2, 1));
        clear = action("×", () -> filter.setText(""));
        clear.setContentDescription("Очистить поиск");
        clear.setGravity(Gravity.CENTER);
        surface(clear, SOFT, 24, 0, true);
        LinearLayout.LayoutParams clearSize = new LinearLayout.LayoutParams(dp(this, 48), dp(this,48));
        clearSize.leftMargin = dp(this, 4);
        search.addView(clear, clearSize);
        add(body, search, 12);
        refresh = action("Обновить", () -> update(true));
        refresh.setContentDescription("Обновить сохранённый каталог");

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        allTab = action("Все", () -> select(-1));
        allTab.setGravity(Gravity.CENTER);
        allTab.setMinWidth(dp(this, 56));
        nav.addView(allTab, new LinearLayout.LayoutParams(-2, -2));
        for (int i = 0; i < tabs.length; i++) {
            final int tab = i;
            tabs[i] = action(LABELS[i], () -> select(tab));
            tabs[i].setTextSize(14);
            pad(tabs[i], 12, 8);
            tabs[i].setGravity(android.view.Gravity.CENTER);
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(-2, -2);
            cell.leftMargin = dp(this, 8);
            nav.addView(tabs[i], cell);
        }
        android.widget.HorizontalScrollView tabsScroll = new android.widget.HorizontalScrollView(this);
        tabsScroll.setHorizontalScrollBarEnabled(false);
        tabsScroll.setFillViewport(false);
        tabsScroll.addView(nav);
        add(body, tabsScroll, 12);
        LinearLayout snapshot = new LinearLayout(this);
        snapshot.setGravity(Gravity.CENTER_VERTICAL);
        snapshot.addView(status, new LinearLayout.LayoutParams(0, -2, 1f));
        surface(refresh, SOFT, 20, 0, true);
        refresh.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams updateSize = new LinearLayout.LayoutParams(-2,-2);
        updateSize.leftMargin = dp(this, 8);
        snapshot.addView(refresh, updateSize);
        add(body, snapshot, 8);
        scroll = new ScrollView(this);
        cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.VERTICAL);
        cards.setClipChildren(false);cards.setClipToPadding(false);pad(cards,4,4);
        scroll.addView(cards);
        body.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        body.setOnApplyWindowInsetsListener((view, insets) -> {
            ThemeStore.protectNavigation(view,insets);
            view.setPadding(dp(this, 16) + insets.getSystemWindowInsetLeft(),
                dp(this, 12) + insets.getSystemWindowInsetTop(),
                dp(this, 16) + insets.getSystemWindowInsetRight(),
                dp(this, 12) + insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        filter.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                String next = CatalogSnapshot.query(text.toString());
                if (next.equals(query)) { updateClear(); return; }
                query = next;
                restoreScroll = 0;
                paint();
            }
            @Override public void afterTextChanged(Editable text) { }
        });
        filter.setOnEditorActionListener((v, action, key) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            InputMethodManager keyboard = getSystemService(InputMethodManager.class);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(filter.getWindowToken(), 0);
            filter.clearFocus();
            return true;
        });
        setContentView(body);
        body.requestFocus();
        body.requestApplyInsets();
        store.read(CatalogStore.KARETA, value -> {
            if (isFinishing() || isDestroyed()) return;
            readingCache = false;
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
        view.setMinHeight(dp(this, 48));
        view.setGravity(android.view.Gravity.CENTER_VERTICAL);
        view.setFocusable(true);
        view.setOnClickListener(v -> callback.run());
        DashboardSurface.card(view,24,true);
        return view;
    }

    private void update(boolean force) {
        if (readingCache || refreshing) return;
        refreshing = true;
        paint();
        store.refreshKareta(force, (result, snapshot) -> {
            if (isFinishing() || isDestroyed()) return;
            refreshing = false;
            outcome = result;
            if (snapshot != null) cached = snapshot;
            paint();
        });
    }

    private void select(int tab) {
        if (selected != tab) {
            selected = tab;
            restoreScroll = 0;
            paint();
        }
    }

    private void paint() {
        int generation = ++paintGeneration;
        styleTab(allTab, selected == -1);
        for (int i = 0; i < tabs.length; i++) styleTab(tabs[i], selected == i);
        updateClear();
        refresh.setEnabled(!readingCache && !refreshing);
        refresh.setText(refreshing ? "Обновляю…" : "Обновить");
        int previousY = scroll.getScrollY();
        cards.removeAllViews();
        String stamp = cached == null || cached.fetched <= 0 ? null
            : DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(new Date(cached.fetched));
        String caption = outcome.label(cached != null, stamp);
        if (readingCache) caption = "Читаю сохранённый каталог…";
        else if (refreshing) caption = cached == null ? "Загружаю каталог…"
            : "Обновляю. " + CatalogRefreshState.CACHE_ONLY.label(true, stamp);
        status.setText(caption);
        if (cached == null) return;
        String section = selected < 0 ? null : SECTIONS[selected];
        List<CatalogSnapshot.Card> shown = cached.filtered(section, query);
        for (CatalogSnapshot.Card item : shown) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            pad(row, 12, 16);
            DashboardSurface.card(row,20,true);
            row.setFocusable(true);
            String kind = catalogKind(item.section);
            row.setContentDescription("Открыть карточку: " + item.title + ", " + kind);
            row.setOnClickListener(view -> startActivity(new Intent(this, CatalogDetailActivity.class)
                .putExtra("section", item.section).putExtra("card_id", item.id)));
            HomeStyle.Icon icon = new HomeStyle.Icon(this, catalogIcon(item.section), GRAPHITE);
            DashboardSurface.badge(icon,16,false);
            row.addView(icon, new LinearLayout.LayoutParams(dp(this,56), dp(this,56)));
            LinearLayout copy = new LinearLayout(this);
            copy.setOrientation(LinearLayout.VERTICAL);
            add(copy, label(this, kind, 12, ACCENT, true), 0);
            add(copy, label(this, item.title, 17, INK, true), 4);
            if (!item.detail.isEmpty()) {
                TextView summary = label(this, item.detail, 14, MUTED, false);
                summary.setMaxLines(2);
                summary.setEllipsize(android.text.TextUtils.TruncateAt.END);
                add(copy, summary, 4);
            }
            LinearLayout.LayoutParams remaining = new LinearLayout.LayoutParams(0, -2, 1f);
            remaining.leftMargin = dp(this, 12);
            remaining.rightMargin = dp(this, 8);
            row.addView(copy, remaining);
            row.addView(new HomeStyle.Icon(this, "chevron", GRAPHITE),
                new LinearLayout.LayoutParams(dp(this,24),dp(this,24)));
            add(cards, row, 8);
        }
        if (shown.isEmpty()) add(cards, label(this, query.isEmpty() ? "В сохранённой подборке пока нет карточек."
            : "В сохранённой подборке совпадений нет.", 14, MUTED, false), 16);
        int y = restoreScroll >= 0 ? restoreScroll : previousY;
        // Don't let an older refresh/layout callback restore another result list's scroll.
        scroll.post(() -> {
            if (generation != paintGeneration || isDestroyed()) return;
            scroll.scrollTo(0, y);
            restoreScroll = -1;
        });
    }

    private void updateClear() {
        boolean hasText = filter.length() > 0;
        clear.setEnabled(hasText);
        clear.setVisibility(hasText ? View.VISIBLE : View.INVISIBLE);
    }

    private void styleTab(TextView tab, boolean active) {
        tab.setSelected(active);
        tab.setTextColor(active ? android.graphics.Color.WHITE : ThemeStore.foreground(tab.getContext(),GRAPHITE));
        if(active){surface(tab,GRAPHITE,24,0,true);tab.setElevation(dp(tab.getContext(),2));}else DashboardSurface.card(tab,24,true);
    }
}
