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

public final class CatalogDetailActivity extends Activity {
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
        getWindow().setStatusBarColor(BACK);
        getWindow().setNavigationBarColor(BACK);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BACK);
        pad(page, 18, 12);

        add(page, sectionHeader(this, "Карета", fromDraft ? "Карета · Услуга из черновика"
            : "Карета · Карточка каталога", this::finish), 0);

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
        if (fromDraft) {
            add(content, detailAction("Вернуться к черновику", this::finish), 12);
        } else {
            ServiceDraft draft = ServiceDraft.fromCard(card);
            if (draft != null) add(content, detailAction("Создать черновик  ›",
                () -> startActivity(ServiceDraftActivity.forCard(this, draft))), 12);
        }
    }

    private TextView detailAction(String caption, Runnable run) {
        TextView button = label(this, caption, 16, ACCENT, true);
        button.setMinHeight(dp(this, 48));
        button.setGravity(android.view.Gravity.CENTER_VERTICAL);
        pad(button, 14, 8);
        surface(button, TINT, 14, BORDER, true);
        button.setFocusable(true);
        button.setOnClickListener(v -> run.run());
        return button;
    }
}
