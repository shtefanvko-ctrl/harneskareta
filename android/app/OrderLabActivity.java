package org.microcore.genesis.lab;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import static org.microcore.genesis.lab.HomeStyle.*;

public final class OrderLabActivity extends Activity {
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    static { System.loadLibrary("microcore_android"); }
    private static native String nativeOrder(String directory, int command);
    private TextView status, client, master;
    private String persisted;
    private boolean lan;
    private String peer, route, local;
    private static native String nativeLanOrder(String directory, String peer, String route, String local, int command);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        lan = getIntent().getBooleanExtra("lan", false);
        android.content.SharedPreferences trust = getSharedPreferences("lab-trust", MODE_PRIVATE);
        peer = trust.getString("peer", "");
        route = trust.getString("route", "");
        local = trust.getString("local", "");
        getWindow().setStatusBarColor(BACK);
        getWindow().setNavigationBarColor(BACK);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BACK);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        pad(page, 18, 14);
        scroll.addView(page);

        add(page, action("‹  Гермес", this::finish), 0);
        TextView title = label(this, lan ? "Тестовая заявка · Linux" : "Тестовая заявка", 28, INK, true);
        title.setAccessibilityHeading(true);
        add(page, title, 16);
        add(page, label(this, "Диагностика автомобиля", 17, INK, true), 8);
        add(page, label(this, lan ? "Клиент здесь, тестовый мастер подтверждает в терминале Linux."
            : "Две тестовые роли на этом устройстве. Реальный заказ не создаётся.", 14, MUTED, false), 6);
        if (!lan) add(page, action("Проверить с Linux-узлом  ›", () -> startActivity(
            new android.content.Intent(this, OrderLabActivity.class).putExtra("lan", true))), 10);
        status = label(this, "", 16, INK, true);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(page, status, 18);
        client = action("Клиент: отправить заявку", () -> action(1));
        master = action(lan ? "Проверить подтверждение" : "Мастер: принять заявку", () -> action(2));
        add(page, client, 14);
        add(page, master, 8);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(scroll);
        scroll.requestApplyInsets();
        if (lan && (local.isEmpty() || !ReconnectPlan.validPeer(peer, route))) {
            status.setText("Сначала подтверди Linux-узел через QR Гермеса.");
            client.setEnabled(false);
            master.setEnabled(false);
        } else action(0);
    }

    private TextView action(String caption, Runnable run) {
        TextView text = label(this, caption, 15, ACCENT, true);
        pad(text, 12, 8);
        text.setMinHeight(dp(this, 48));
        text.setGravity(Gravity.CENTER_VERTICAL);
        surface(text, PAPER, 14, BORDER, true);
        text.setFocusable(true);
        text.setOnClickListener(v -> run.run());
        return text;
    }

    private void action(int command) {
        client.setEnabled(false);
        master.setEnabled(false);
        status.setText("Проверяю журнал заявки…");
        String path = new File(getNoBackupFilesDir(), lan ? "genesis-lab" : "genesis-order-lab").getAbsolutePath();
        WORK.execute(() -> {
            String result = run(path, command);
            // Recover the actual committed client status after a transport error.
            String current = result != null ? result : run(path, 0);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                persisted = current;
                String label = "accepted".equals(persisted) ? "Мастер принял. Клиент получил подтверждение."
                    : "waiting".equals(persisted) ? "Заявка ожидает подтверждения мастером."
                    : "empty".equals(persisted) ? "Заявки пока нет." : "Журнал недоступен.";
                status.setText(result == null ? label + (lan
                    ? "\nLinux не подтвердил обмен. Проверь окно в терминале и повтори."
                    : "\nОбмен не завершён. Можно повторить.") : label);
                client.setEnabled("empty".equals(persisted) || "waiting".equals(persisted));
                master.setEnabled("waiting".equals(persisted));
                client.setText("waiting".equals(persisted) ? "Клиент: повторить передачу" : "Клиент: отправить заявку");
            });
        });
    }

    private String run(String path, int command) {
        return lan ? nativeLanOrder(path, peer, route, local, command) : nativeOrder(path, command);
    }
}
