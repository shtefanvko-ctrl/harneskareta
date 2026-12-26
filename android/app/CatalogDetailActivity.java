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

public final class CatalogDetailActivity extends ThemedActivity {
    private LinearLayout content;
    private boolean fromDraft;

    static Intent forSavedDraft(Activity activity, ServiceDraft draft) {
        // Share the public card reference only, never the local draft or its preferred time.
        return new Intent(activity, CatalogDetailActivity.class).putExtra("source", ServiceDraft.SOURCE)
            .putExtra("card_id", draft.id).putExtra("from_saved_draft", true);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        fromDraft = getIntent().getBooleanExtra("from_saved_draft", false);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);page.setClipChildren(false);page.setClipToPadding(false);
        page.setBackgroundColor(ThemeStore.background(page.getContext(),BACK));
        pad(page, 16, 12);

        add(page, sectionHeader(this, "Карета", fromDraft ? "Услуга из черновика"
            : "Карточка каталога", this::finish), 0);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);content.setClipChildren(false);content.setClipToPadding(false);
        add(content, label(this, "Открываю сохранённую карточку…", 15, MUTED, false), 0);
        add(page, content, 16);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(ThemeStore.background(scroll.getContext(),BACK));
        scroll.addView(page);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            ThemeStore.protectNavigation(view,insets);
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
        String source = fromDraft ? getIntent().getStringExtra("source") : CatalogStore.KARETA;
        // Only the existing public snapshot can satisfy the reference; never fetch here.
        if (!CatalogStore.KARETA.equals(source)) {
            render(null, source, section, id);
            return;
        }
        CatalogStore.get(this).read(source, snapshot -> {
            if (!isFinishing() && !isDestroyed()) render(snapshot, source, section, id);
        });
    }

    private void render(CatalogSnapshot snapshot, String source, String section, String id) {
        content.removeAllViews();
        CatalogSnapshot.Card card = fromDraft ? ServiceDraft.linkedCard(source, id, snapshot)
            : snapshot == null ? null : snapshot.find(section, id);
        if (card == null) {
            add(content, label(this, "Карточки нет в сохранённом каталоге", 22, INK, true), 0);
            add(content, label(this, fromDraft ? "Черновик и выбранное время сохранены. Карточка снова откроется, если появится в каталоге."
                : "Вернись к результатам и обнови каталог, когда будет интернет.", 15, MUTED, false), 8);
            if (fromDraft) add(content, detailAction("Вернуться к черновику", this::finish), 12);
            return;
        }

        String kind = catalogKind(card.section);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        DashboardSurface.card(panel,24,false);
        pad(panel, 16, 16);
        HomeStyle.Icon emblem = new HomeStyle.Icon(this, catalogIcon(card.section), GRAPHITE);
        DashboardSurface.badge(emblem,20,false);
        panel.addView(emblem, new LinearLayout.LayoutParams(dp(this, 64),dp(this,64)));
        add(panel, label(this, kind + " · kareta.kz", 13, ACCENT, true), 16);
        TextView title = label(this, card.title, 28, INK, true);
        title.setAccessibilityHeading(true);
        add(panel, title, 8);
        add(panel, label(this, card.detail.isEmpty() ? "Подробности не сохранены." : card.detail, 16, INK, false), 16);
        add(content, panel, 0);
        String date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(new Date(snapshot.fetched));
        boolean fresh = snapshot.freshAt(System.currentTimeMillis());
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        pad(info, 16, 12);
        DashboardSurface.card(info,20,false);
        add(info, label(this, "Данные каталога", 14, INK, true), 0);
        add(info, label(this, (fresh ? "Снимок от " : "Данные могли измениться. Снимок от ") + date,
            13, fresh ? MUTED : WARNING, false), 4);
        add(info, label(this, "Цена и свободное время не проверены.", 13, MUTED, false), 4);
        add(content, info, 12);
        if (fromDraft) {
            add(content, detailAction("Вернуться к черновику", this::finish), 12);
        } else {
            ServiceDraft draft = ServiceDraft.fromCard(card);
            if (draft != null) add(content, detailAction("Создать черновик  ›",
                () -> startActivity(ServiceDraftActivity.forCard(this, draft))), 12);
        }
    }

    private TextView detailAction(String caption, Runnable run) {
        TextView button = label(this, caption, 16, PAPER, true);
        button.setMinHeight(dp(this, 52));
        button.setGravity(android.view.Gravity.CENTER);
        pad(button, 16, 12);
        surface(button, GRAPHITE, 24, 0, true);
        button.setFocusable(true);
        button.setOnClickListener(v -> run.run());
        return button;
    }
}
