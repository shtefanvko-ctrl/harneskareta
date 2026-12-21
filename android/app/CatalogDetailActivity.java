package org.microcore.genesis.lab;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.DateFormat;
import java.util.Date;
import static org.microcore.genesis.lab.HomeStyle.*;

public final class CatalogDetailActivity extends Activity {
    private LinearLayout content;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BACK);
        getWindow().setNavigationBarColor(BACK);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BACK);
        pad(page, 18, 12);

        add(page, sectionHeader(this, "Карета", "Карета · Карточка каталога", this::finish), 0);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        add(content, label(this, "Открываю сохранённую карточку…", 15, MUTED, false), 0);
        add(page, content, 16);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BACK);
        scroll.addView(page);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(scroll);
        scroll.requestApplyInsets();
    }

    @Override protected void onResume() {
        super.onResume();
        String section = getIntent().getStringExtra("section");
        String id = getIntent().getStringExtra("card_id");
        // A detail screen never downloads data. Use the same persisted source and section as the list.
        CatalogStore.get(this).read(CatalogStore.KARETA, snapshot -> {
            if (!isFinishing() && !isDestroyed()) render(snapshot, section, id);
        });
    }

    private void render(CatalogSnapshot snapshot, String section, String id) {
        content.removeAllViews();
        CatalogSnapshot.Card card = snapshot == null ? null : snapshot.find(section, id);
        if (card == null) {
            add(content, label(this, "Карточки нет в сохранённом каталоге", 22, INK, true), 0);
            add(content, label(this, "Вернись к результатам и обнови каталог, когда будет интернет.", 15, MUTED, false), 8);
            return;
        }

        String kind = CatalogSnapshot.SERVICES.equals(card.section) ? "Услуга"
            : CatalogSnapshot.MASTERS.equals(card.section) ? "Мастер" : "Организация";
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        surface(panel, PAPER, 20, BORDER, false);
        pad(panel, 16, 14);
        add(panel, label(this, kind + " · kareta.kz", 14, ACCENT, true), 0);
        TextView title = label(this, card.title, 28, INK, true);
        title.setAccessibilityHeading(true);
        add(panel, title, 8);
        add(panel, label(this, card.detail.isEmpty() ? "Подробности не сохранены." : card.detail, 16, INK, false), 12);
        String date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(new Date(snapshot.fetched));
        boolean fresh = snapshot.freshAt(System.currentTimeMillis());
        add(panel, label(this, (fresh ? "Снимок от " : "Данные могли измениться. Снимок от ") + date,
            14, fresh ? MUTED : WARNING, false), 16);
        add(panel, label(this, "Цена и свободное время не проверены.", 14, MUTED, false), 8);
        add(content, panel, 0);
        ServiceDraft draft = ServiceDraft.fromCard(card);
        if (draft != null) {
            TextView open = label(this, "Создать черновик  ›", 16, ACCENT, true);
            open.setMinHeight(dp(this, 48));
            open.setGravity(android.view.Gravity.CENTER_VERTICAL);
            pad(open, 14, 8);
            surface(open, TINT, 14, BORDER, true);
            open.setFocusable(true);
            open.setOnClickListener(v -> startActivity(ServiceDraftActivity.forCard(this, draft)));
            add(content, open, 12);
        }
    }
}
