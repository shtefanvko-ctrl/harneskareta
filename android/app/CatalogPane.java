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

/** Search and selected card inside a single native content frame. */
final class CatalogPane {
    private final Activity host;
    private final Runnable exit,archiveAction;
    private final Bundle state;
    private final String initialQuery;
    private final int initialSection;
    private android.widget.FrameLayout frame;
    private LinearLayout body;
    private boolean closed, detailOpen;
    private String detailSection, detailId;
    CatalogPane(Activity host,String query,int section,Bundle state,Runnable exit,Runnable archiveAction){
        this.host=host;this.initialQuery=query;this.initialSection=section;this.state=state;this.exit=exit;this.archiveAction=archiveAction;
    }
    View view(){return frame;}
    String currentQuery(){return query;}
    void close(){closed=true;}
    boolean back(){
        if(!detailOpen)return false;
        detailOpen=false;detailSection=null;detailId=null;
        frame.removeAllViews();frame.addView(body,new android.widget.FrameLayout.LayoutParams(-1,-1));
        return true;
    }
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

    View create() {
        store=CatalogStore.get(host);
        CatalogPaneState initial=new CatalogPaneState(state==null?initialQuery:state.getString("catalog_query"),state==null?initialSection:state.getInt("catalog_tab"),state==null?0:state.getInt("catalog_scroll"),state==null?null:state.getString("detail_section"),state==null?null:state.getString("detail_id"));
        query=initial.query;selected=initial.tab;
        frame=new android.widget.FrameLayout(host);
        body=new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setClipChildren(false);body.setClipToPadding(false);
        body.setBackgroundColor(ThemeStore.background(body.getContext(),BACK));
        body.setFocusableInTouchMode(true);
        pad(body, 16, 12);

        add(body, sectionHeader(host, "Каталог Кареты", "Услуги, мастера и организации", exit), 0);
        add(body,action("Все "+CatalogDirectory.COUNT+" офлайн-каталогов",archiveAction),6);
        restoreScroll = state == null ? -1 : initial.scroll;
        status = label(host, "Читаю сохранённый каталог…", 13, MUTED, false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout search = new LinearLayout(host);
        search.setGravity(Gravity.CENTER_VERTICAL);
        pad(search, 12, 0);
        DashboardSurface.card(search,24,false);
        search.addView(new HomeStyle.Icon(host, "search", MUTED), new LinearLayout.LayoutParams(dp(host,24),dp(host,24)));
        filter = new EditText(host);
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
        filter.setMinHeight(dp(host, 52));
        filter.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        search.addView(filter, new LinearLayout.LayoutParams(0, -2, 1));
        clear = action("×", () -> filter.setText(""));
        clear.setContentDescription("Очистить поиск");
        clear.setGravity(Gravity.CENTER);
        surface(clear, SOFT, 24, 0, true);
        LinearLayout.LayoutParams clearSize = new LinearLayout.LayoutParams(dp(host, 48), dp(host,48));
        clearSize.leftMargin = dp(host, 4);
        search.addView(clear, clearSize);
        add(body, search, 12);
        refresh = action("Обновить", () -> update(true));
        refresh.setContentDescription("Обновить сохранённый каталог");

        LinearLayout nav = new LinearLayout(host);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        allTab = action("Все", () -> select(-1));
        allTab.setGravity(Gravity.CENTER);
        allTab.setMinWidth(dp(host, 56));
        nav.addView(allTab, new LinearLayout.LayoutParams(-2, -2));
        for (int i = 0; i < tabs.length; i++) {
            final int tab = i;
            tabs[i] = action(LABELS[i], () -> select(tab));
            tabs[i].setTextSize(14);
            pad(tabs[i], 12, 8);
            tabs[i].setGravity(android.view.Gravity.CENTER);
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(-2, -2);
            cell.leftMargin = dp(host, 8);
            nav.addView(tabs[i], cell);
        }
        android.widget.HorizontalScrollView tabsScroll = new android.widget.HorizontalScrollView(host);
        tabsScroll.setHorizontalScrollBarEnabled(false);
        tabsScroll.setFillViewport(false);
        tabsScroll.addView(nav);
        add(body, tabsScroll, 12);
        LinearLayout snapshot = new LinearLayout(host);
        snapshot.setGravity(Gravity.CENTER_VERTICAL);
        snapshot.addView(status, new LinearLayout.LayoutParams(0, -2, 1f));
        surface(refresh, SOFT, 20, 0, true);
        refresh.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams updateSize = new LinearLayout.LayoutParams(-2,-2);
        updateSize.leftMargin = dp(host, 8);
        snapshot.addView(refresh, updateSize);
        add(body, snapshot, 8);

        scroll = new ScrollView(host);
        cards = new LinearLayout(host);
        cards.setOrientation(LinearLayout.VERTICAL);
        cards.setClipChildren(false);cards.setClipToPadding(false);pad(cards,4,4);
        scroll.addView(cards);
        body.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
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
            InputMethodManager keyboard = host.getSystemService(InputMethodManager.class);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(filter.getWindowToken(), 0);
            filter.clearFocus();
            return true;
        });
        frame.addView(body,new android.widget.FrameLayout.LayoutParams(-1,-1));
        body.requestFocus();
        store.read(CatalogStore.KARETA, value -> {
            if (closed || host.isFinishing() || host.isDestroyed()) return;
            readingCache = false;
            cached = value;
            update(false);
            CatalogSnapshot.Card restored=initial.detail(cached);if(restored!=null)openDetail(restored);
        });
        paint();
        return frame;
    }

    Bundle saveState() {
        if(readingCache&&state!=null)return new Bundle(state);
        Bundle state=new Bundle();
        state.putInt("catalog_tab", selected);
        state.putString("catalog_query", query);
        state.putInt("catalog_scroll", restoreScroll >= 0 ? restoreScroll : scroll.getScrollY());
        if(detailOpen){state.putString("detail_section",detailSection);state.putString("detail_id",detailId);}
        return state;
    }

    private TextView action(String name, Runnable callback) {
        TextView view = label(host, name, 14, ACCENT, true);
        pad(view, 8, 8);
        view.setMinHeight(dp(host, 48));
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
            if (closed || host.isFinishing() || host.isDestroyed()) return;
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
        if (cached == null) {
            add(cards,label(host,"Живой каталог ещё не получен. Все локальные справочники доступны без сервера.",14,MUTED,false),12);
            add(cards,action("Открыть офлайн-каталоги",archiveAction),6);
            return;
        }
        String section = selected < 0 ? null : SECTIONS[selected];
        List<CatalogSnapshot.Card> shown = cached.filtered(section, query);
        for (CatalogSnapshot.Card item : shown) {
            LinearLayout row = new LinearLayout(host);
            row.setGravity(Gravity.CENTER_VERTICAL);
            pad(row, 10, 10);
            DashboardSurface.card(row,20,true);
            row.setFocusable(true);
            String kind = catalogKind(item.section);
            row.setContentDescription("Открыть карточку: " + item.title + ", " + kind);
            row.setOnClickListener(view -> openDetail(item));
            LinearLayout badge=new LinearLayout(host);badge.setGravity(Gravity.CENTER);DashboardSurface.badge(badge,14,false);
            badge.addView(new HomeStyle.Icon(host,catalogIcon(item.section),BRAND),new LinearLayout.LayoutParams(dp(host,26),dp(host,26)));
            row.addView(badge,new LinearLayout.LayoutParams(dp(host,44),dp(host,44)));
            LinearLayout copy = new LinearLayout(host);
            copy.setOrientation(LinearLayout.VERTICAL);
            add(copy, label(host, kind, 12, ACCENT, true), 0);
            TextView name=label(host,item.title,16,INK,true);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);add(copy,name,4);
            if (!item.detail.isEmpty()) {
                TextView summary = label(host, item.detail, 14, MUTED, false);
                summary.setMaxLines(2);
                summary.setEllipsize(android.text.TextUtils.TruncateAt.END);
                add(copy, summary, 4);
            }
            LinearLayout.LayoutParams remaining = new LinearLayout.LayoutParams(0, -2, 1f);
            remaining.leftMargin = dp(host, 12);
            remaining.rightMargin = dp(host, 8);
            row.addView(copy, remaining);
            row.addView(new HomeStyle.Icon(host, "chevron", GRAPHITE),
                new LinearLayout.LayoutParams(dp(host,24),dp(host,24)));
            add(cards, row, 8);
        }
        if (shown.isEmpty()) {
            add(cards,label(host,query.isEmpty()?"Живой каталог пока пуст. Локальные справочники доступны без сервера.":"Совпадений в живом каталоге нет. Можно искать в локальных источниках.",14,MUTED,false),12);
            add(cards,action("Открыть офлайн-каталоги",archiveAction),6);
        }
        int y = restoreScroll >= 0 ? restoreScroll : previousY;
        // Don't let an older refresh/layout callback restore another result list's scroll.
        scroll.post(() -> {
            if (generation != paintGeneration || closed || host.isDestroyed()) return;
            scroll.scrollTo(0, y);
            restoreScroll = -1;
        });
    }

    private void openDetail(CatalogSnapshot.Card card){
        if(closed||cached==null)return;
        long timestamp=cached.fetched;
        LinearLayout panel=new LinearLayout(host);panel.setOrientation(LinearLayout.VERTICAL);pad(panel,16,8);
        add(panel,sectionHeader(host,catalogKind(card.section),"Карточка каталога",this::back),0);
        LinearLayout content=new LinearLayout(host);content.setOrientation(LinearLayout.VERTICAL);pad(content,12,12);DashboardSurface.card(content,20,false);
        add(content,label(host,card.title,21,INK,true),0);
        add(content,label(host,card.detail.isEmpty()?"Подробности не сохранены.":card.detail,14,INK,false),8);
        add(panel,content,8);
        String date=timestamp<=0?"дата неизвестна":DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(timestamp));
        add(panel,label(host,"Снимок каталога: "+date+". Цена и свободное время не подтверждены.",13,MUTED,false),8);
        ServiceDraft draft=ServiceDraft.fromCard(card);
        if(draft!=null)add(panel,action("Создать черновик",()->host.startActivity(ServiceDraftActivity.forCard(host,draft))),8);
        ScrollView detail=new ScrollView(host);detail.setFillViewport(true);detail.addView(panel);
        detailOpen=true;detailSection=card.section;detailId=card.id;
        frame.removeAllViews();frame.addView(detail,new android.widget.FrameLayout.LayoutParams(-1,-1));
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
