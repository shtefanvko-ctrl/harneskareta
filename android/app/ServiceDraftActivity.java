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
        root.setClipChildren(false);
        root.setClipToPadding(false);
        add(root, sectionHeader(this, "Мои заявки", "KARETA.KZ · локальный черновик", this::finish), 0);
        ScrollView viewport = new ScrollView(this);
        viewport.setVerticalScrollBarEnabled(false);
        viewport.setClipToPadding(false);
        stage = new LinearLayout(this);
        stage.setOrientation(LinearLayout.VERTICAL);
        stage.setClipChildren(false);
        stage.setClipToPadding(false);
        stage.setPadding(dp(this,2),0,dp(this,2),dp(this,12));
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
        if (notice != null) {
            TextView state = label(this, notice, 13, ACCENT, true);
            pad(state,12,8); surface(state,TINT,14,0,false);
            state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            add(stage,state,8);
        }
        if (selected == null) {
            LinearLayout empty = card();
            add(empty,label(this,"Пока нет черновика",19,INK,true),0);
            add(empty,label(this,"Выбери услугу из сохранённого каталога, чтобы подготовить заявку.",14,MUTED,false),6);
            add(empty,action("Открыть каталог","search",true,() ->
                startActivity(new Intent(this,CatalogActivity.class).putExtra("catalog_section",-1))),12);
            add(stage,empty,12);
            return;
        }
        LinearLayout panel = card();
        TextView state = label(this,candidate == null ? "Сохранён на телефоне" : "Новый черновик",12,ACCENT,true);
        state.setGravity(Gravity.CENTER_VERTICAL);
        add(panel,state,0);
        TextView title = label(this,selected.title,20,INK,true);
        title.setAccessibilityHeading(true);
        // Full service identity remains available in the content description and original card.
        title.setMaxLines(3);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setContentDescription(selected.title);
        add(panel,title,6);
        add(panel,label(this,"Не отправлен мастеру. Цена и запись не подтверждены.",13,MUTED,false),4);
        add(stage,panel,10);

        LinearLayout time = card();
        add(time,label(this,"Когда удобно?",17,INK,true),0);
        add(time,action(selected.preferredTime.label,"route",false,() -> choosePreferredTime(selected)),7);
        add(time,label(this,"Предпочтение, а не бронь времени.",12,MUTED,false),4);
        add(stage,time,8);

        if (candidate != null) {
            boolean replacesExisting = selected.replaces(existing);
            if (replacesExisting) {
                LinearLayout prior=card();
                add(prior,label(this,"Есть сохранённый черновик",14,INK,true),0);
                TextView priorTitle=label(this,existing.title,13,MUTED,false);
                priorTitle.setMaxLines(2); priorTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
                priorTitle.setContentDescription(existing.title);
                add(prior,priorTitle,4);
                add(prior,action("Открыть сохранённый","orders",false,this::openSavedDraft),6);
                add(stage,prior,8);
            }
            add(stage,action(replacesExisting ? "Заменить черновик…" : "Сохранить на телефоне",
                "orders",true,() -> save(selected)),10);
        } else {
            add(stage,action("Открыть карточку услуги","tools",false,
                () -> startActivity(CatalogDetailActivity.forSavedDraft(this, selected))),8);
            LinearLayout testing=card();
            add(testing,label(this,"Учебная проверка связи",16,INK,true),0);
            add(testing,label(this,"Отдельная тестовая заявка. Твой черновик не передаётся.",13,MUTED,false),5);
            add(testing,action("Проверить связь","activity",false,this::confirmTest),8);
            add(stage,testing,8);
            TextView remove=label(this,"Удалить черновик",13,WARNING,false);
            remove.setGravity(Gravity.CENTER);
            remove.setMinHeight(dp(this,48));
            remove.setFocusable(true);
            surface(remove,BACK,12,0,true);
            remove.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Удалить локальный черновик?").setNegativeButton("Отмена", null)
                .setPositiveButton("Удалить", (dialog, which) -> {
                    ServiceDraft current=stored();
                    if(current==null || !current.id.equals(selected.id)){
                        render("Черновик изменился. Проверь его перед удалением.");
                        return;
                    }
                    render(preferences.edit().remove("draft").commit()
                        ? "Черновик удалён." : "Не удалось удалить черновик.");
                }).show());
            add(stage,remove,6);
        }
    }

    private LinearLayout card() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        pad(panel,12,10);
        surface(panel,PAPER,18,BORDER,false);
        panel.setElevation(dp(this,1));
        return panel;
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

    private LinearLayout action(String caption, String icon, boolean primary, Runnable run) {
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(this,48));
        pad(row,12,8);
        surface(row,primary?GRAPHITE:PAPER,14,primary?0:BORDER,true);
        int foreground=primary?PAPER:INK;
        row.addView(new HomeStyle.Icon(this,icon,primary?PAPER:BRAND),
            new LinearLayout.LayoutParams(dp(this,24),dp(this,24)));
        TextView title=label(this,caption,14,foreground,true);
        title.setMaxLines(2); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams width=new LinearLayout.LayoutParams(0,-2,1);
        width.leftMargin=dp(this,8);
        row.addView(title,width);
        if(!primary) row.addView(new HomeStyle.Icon(this,"chevron",MUTED),
            new LinearLayout.LayoutParams(dp(this,20),dp(this,20)));
        row.setContentDescription(caption);
        row.setFocusable(true); row.setOnClickListener(v -> run.run());
        return row;
    }
}
