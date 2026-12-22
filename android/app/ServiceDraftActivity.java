package org.microcore.genesis.lab;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import static org.microcore.genesis.lab.HomeStyle.*;

public final class ServiceDraftActivity extends Activity {
    private LinearLayout stage;
    private SharedPreferences preferences;
    private ServiceDraft candidate;

    static Intent forCard(Activity activity, ServiceDraft card) {
        return new Intent(activity, ServiceDraftActivity.class).putExtra("card", card.encode());
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        candidate = ServiceDraft.read(saved == null ? getIntent().getStringExtra("card") : saved.getString("card"));
        preferences = getSharedPreferences("service-draft-preview", MODE_PRIVATE);
        if (saved == null && candidate != null) candidate = candidate.retainPreferenceFrom(stored());
        getWindow().setStatusBarColor(BACK);
        getWindow().setNavigationBarColor(BACK);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BACK);
        add(root, sectionHeader(this, "Черновик", "Карета · На этом телефоне", this::finish), 0);
        ScrollView viewport = new ScrollView(this);
        stage = new LinearLayout(this);
        stage.setOrientation(LinearLayout.VERTICAL);
        viewport.addView(stage);
        root.addView(viewport, new LinearLayout.LayoutParams(-1, 0, 1));
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(dp(this, 16) + insets.getSystemWindowInsetLeft(), dp(this, 10) + insets.getSystemWindowInsetTop(),
                dp(this, 16) + insets.getSystemWindowInsetRight(), dp(this, 10) + insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(root);
        root.requestApplyInsets();
        render(null);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("card", candidate == null ? null : candidate.encode());
        super.onSaveInstanceState(state);
    }

    private ServiceDraft stored() {
        return ServiceDraft.read(preferences.getString("draft", null));
    }

    private void render(String notice) {
        stage.removeAllViews();
        ServiceDraft existing = stored();
        ServiceDraft selected = candidate == null ? existing : candidate;
        if (notice != null) add(stage, label(this, notice, 14, ACCENT, true), 12);
        add(stage, label(this, "Только на этом телефоне. Заявка не отправляется в Карету или мастеру.",
            15, MUTED, false), 14);
        if (selected == null) {
            add(stage, label(this, "Черновика пока нет. Открой услугу в каталоге Кареты.",
                16, INK, true), 14);
            return;
        }
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        pad(panel, 14, 12);
        surface(panel, PAPER, 16, BORDER, false);
        TextView title = label(this, selected.title, 23, INK, true);
        title.setAccessibilityHeading(true);
        add(panel, title, 0);
        add(panel, label(this, "Цена, время и мастер не подтверждены.", 14, MUTED, false), 8);
        add(panel, button("Удобное время: " + selected.preferredTime.label + "  ›",
            () -> choosePreferredTime(selected)), 10);
        add(panel, label(this, "Это предпочтение, а не запись. Время не бронируется.", 13, MUTED, false), 4);
        add(stage, panel, 14);
        if (candidate != null) {
            boolean replacesExisting = selected.replaces(existing);
            add(stage, button(replacesExisting ? "Заменить черновик…" : "Сохранить на телефоне",
                () -> save(selected)), 12);
            if (replacesExisting) {
                add(stage, label(this, "Уже сохранён: «" + existing.title + "».", 14, MUTED, false), 8);
                add(stage, button("Открыть сохранённый черновик  ›", this::openSavedDraft), 8);
            }
        } else {
            add(stage, button("Открыть карточку услуги  ›",
                () -> startActivity(CatalogDetailActivity.forSavedDraft(this, selected))), 12);
            add(stage, button("Проверить связь с тестовым мастером  ›", this::confirmTest), 12);
            add(stage, label(this, "Для проверки используется отдельная учебная заявка. Черновик остаётся на телефоне.",
                14, MUTED, false), 6);
            add(stage, button("Удалить черновик", () -> new AlertDialog.Builder(this)
                .setTitle("Удалить локальный черновик?").setNegativeButton("Отмена", null)
                .setPositiveButton("Удалить", (dialog, which) -> render(preferences.edit().remove("draft").commit()
                    ? "Черновик удалён." : "Не удалось удалить черновик.")).show()), 12);
        }
    }

    private void choosePreferredTime(ServiceDraft draft) {
        ServiceDraft.PartOfDay[] options = ServiceDraft.PartOfDay.values();
        String[] labels = new String[options.length];
        for (int i = 0; i < options.length; i++) labels[i] = options[i].label;
        int[] selection = {draft.preferredTime.ordinal()};
        boolean editingSaved = candidate == null;
        new AlertDialog.Builder(this)
            .setTitle("Когда тебе удобно?")
            .setSingleChoiceItems(labels, selection[0], (dialog, which) -> selection[0] = which)
            .setNegativeButton("Отмена", null)
            .setPositiveButton(editingSaved ? "Сохранить" : "Выбрать", (dialog, which) -> {
                ServiceDraft.PartOfDay choice = options[selection[0]];
                if (!editingSaved) {
                    candidate = draft.withPreferredTime(choice);
                    render(null);
                    return;
                }
                ServiceDraft current = stored();
                if (current == null || !current.id.equals(draft.id)) {
                    render("Черновик изменился. Выбери время ещё раз.");
                    return;
                }
                write(current.withPreferredTime(choice));
            })
            .show();
    }

    private void confirmTest() {
        new AlertDialog.Builder(this).setTitle("Открыть тестовый обмен?")
            .setMessage("Связь проверяется через сопряжённый Linux-узел. Карточка услуги и черновик не передаются. На следующем экране отправку нужно запустить отдельно.")
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Открыть тест", (dialog, which) -> startActivity(
                new Intent(this, OrderLabActivity.class).putExtra("lan", true)))
            .show();
    }

    private void openSavedDraft() {
        candidate = null;
        render(null);
    }

    private void save(ServiceDraft draft) {
        String original = preferences.getString("draft", null);
        ServiceDraft existing = ServiceDraft.read(original);
        if (draft.replaces(existing)) {
            new AlertDialog.Builder(this).setTitle("Заменить сохранённый черновик?")
                .setMessage("Сейчас сохранён «" + existing.title + "». Если заменить его на «"
                    + draft.title + "», прежнего черновика больше не будет.")
                .setNeutralButton("Отмена", null)
                .setNegativeButton("Оставить прежний", (dialog, which) -> openSavedDraft())
                .setPositiveButton("Заменить", (dialog, which) -> {
                    if (!java.util.Objects.equals(original, preferences.getString("draft", null))) {
                        render("Сохранённый черновик изменился. Проверь его перед заменой.");
                        return;
                    }
                    write(draft);
                }).show();
        } else write(draft);
    }

    private void write(ServiceDraft draft) {
        if (preferences.edit().putString("draft", draft.encode()).commit()) {
            candidate = null;
            render("Черновик сохранён на этом телефоне.");
        } else render("Не удалось сохранить черновик.");
    }

    private TextView button(String caption, Runnable run) {
        TextView button = label(this, caption, 15, ACCENT, true);
        button.setMinHeight(dp(this, 48));
        button.setGravity(Gravity.CENTER_VERTICAL);
        pad(button, 12, 8);
        surface(button, PAPER, 14, BORDER, true);
        button.setFocusable(true);
        button.setOnClickListener(v -> run.run());
        return button;
    }
}
