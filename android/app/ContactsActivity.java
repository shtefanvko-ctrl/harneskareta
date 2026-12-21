package org.microcore.genesis.lab;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Bundle;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import static org.microcore.genesis.lab.HomeStyle.*;

public final class ContactsActivity extends Activity {
    private static final int READ = 50;
    private static final int LIMIT = 1000;
    private final ExecutorService reader = Executors.newSingleThreadExecutor();
    private final ArrayList<String[]> entries = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private TextView status, access;
    private boolean loading;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BACK);
        getWindow().setNavigationBarColor(BACK);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BACK);
        add(page, sectionHeader(this, "Контакты", "Гермес · Только на телефоне", this::finish), 0);
        status = label(this, "", 14, MUTED, false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(page, status, 12);
        access = label(this, "Разрешить доступ", 16, ACCENT, true);
        access.setGravity(Gravity.CENTER);
        access.setMinHeight(dp(this, 48));
        access.setFocusable(true);
        surface(access, PAPER, 14, BORDER, true);
        access.setOnClickListener(v -> requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, READ));
        add(page, access, 8);
        ListView list = new ListView(this);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, row, position, key) -> {
            if (position >= entries.size() || !hasAccess()) return;
            String[] contact = entries.get(position);
            new AlertDialog.Builder(this).setTitle(contact[0]).setMessage(contact[1])
                .setPositiveButton("Закрыть", null).show();
        });
        page.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        page.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(dp(this, 16) + insets.getSystemWindowInsetLeft(), dp(this, 10) + insets.getSystemWindowInsetTop(),
                dp(this, 16) + insets.getSystemWindowInsetRight(), dp(this, 10) + insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(page);
        page.requestApplyInsets();
    }

    @Override protected void onResume() {
        super.onResume();
        update();
    }

    private boolean hasAccess() {
        return checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED;
    }

    private void update() {
        if (!hasAccess()) {
            access.setVisibility(View.VISIBLE);
            status.setText("Для списка разреши чтение контактов. Номера не сохраняются в приложении и не отправляются.");
            entries.clear();
            adapter.clear();
            return;
        }
        access.setVisibility(View.GONE);
        if (loading) return;
        loading = true;
        status.setText("Открываю список контактов…");
        reader.execute(() -> {
            ArrayList<String[]> loaded = new ArrayList<>();
            LinkedHashSet<String> seen = new LinkedHashSet<>();
            boolean ok = false, truncated = false;
            // Local provider only. Never log, persist, or send any row.
            try (Cursor rows = getContentResolver().query(Phone.CONTENT_URI,
                    new String[]{Phone.DISPLAY_NAME, Phone.NUMBER}, null, null,
                    Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC")) {
                if (rows != null) {
                    ok = true;
                    for (int scanned = 0; rows.moveToNext(); scanned++) {
                        if (scanned == LIMIT) { truncated = true; break; }
                        String name = rows.getString(0), number = rows.getString(1);
                        if (number == null || number.trim().isEmpty()) continue;
                        if (name == null || name.trim().isEmpty()) name = "Без имени";
                        if (seen.add(name + "\n" + number)) loaded.add(new String[]{name, number});
                    }
                }
            } catch (RuntimeException unavailable) {
                loaded.clear();
                ok = false;
            }
            final boolean available = ok, more = truncated;
            runOnUiThread(() -> {
                loading = false;
                if (isFinishing() || isDestroyed()) return;
                if (!hasAccess()) { update(); return; }
                entries.clear();
                entries.addAll(loaded);
                ArrayList<String> names = new ArrayList<>(entries.size());
                for (String[] contact : entries) names.add(contact[0]);
                adapter.setNotifyOnChange(false);
                adapter.clear();
                adapter.addAll(names);
                adapter.notifyDataSetChanged();
                status.setText(!available ? "Список Android недоступен." : entries.isEmpty()
                    ? "На телефоне нет доступных контактов с номерами."
                    : (more ? "Показаны первые записи · " : "") + "Нажми на имя, чтобы увидеть номер.");
            });
        });
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(request, permissions, grants);
        if (request == READ) update();
    }

    @Override protected void onDestroy() {
        reader.shutdownNow();
        super.onDestroy();
    }
}
