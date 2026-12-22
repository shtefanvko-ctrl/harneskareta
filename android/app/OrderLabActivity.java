package org.microcore.genesis.lab;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
    private TextView status, client, master, refresh, discard, roleHeading, roleSwitch, decline;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final OrderStatusRetry retries = new OrderStatusRetry();
    private final Runnable pullAck = () -> action(OrderStatusRetry.PULL_ACK, true);
    private static final int SAVE_LOCAL = 3;
    private static final int DISCARD_LOCAL = 4;
    private static final int READ_LOCAL_MASTER = 5;
    private static final int DECLINE_LOCAL = 6;
    private int clientCommand;
    private volatile boolean visible;
    private boolean busy;
    private boolean lan, localMaster;
    private OrderLabStatus savedLocalMaster = OrderLabStatus.UNAVAILABLE;
    private String peer, route, local;
    private static native String nativeLanOrder(String directory, String peer, String route, String local, int command);

    private static native String nativeSavedTransfer(String directory, String peer, String local);

    private static native long nativeSavedAttemptMs(String directory, String peer, String local);

    private static native String nativeRecoverAckRoute(String directory, String peer, String oldRoute, String local);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        lan = getIntent().getBooleanExtra("lan", false);
        localMaster = !lan && state != null && state.getBoolean("localMaster");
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

        add(page, sectionHeader(this, "Тестовая заявка",
            lan ? "Карета · Сопряжённый Linux" : "Карета · На этом телефоне", this::finish), 0);
        add(page, label(this, "Учебный пример: диагностика автомобиля", 17, INK, true), 8);
        add(page, label(this, lan ? "Клиент здесь, тестовый мастер отвечает в терминале Linux."
            : "Две тестовые роли на этом устройстве. Реальный заказ не создаётся.", 14, MUTED, false), 6);
        if (lan) add(page, label(this, "Статус читается с телефона. Для обмена с Linux нажми «Передать» или «Проверить подтверждение».",
            13, MUTED, false), 6);
        if (!lan) add(page, action("Проверить с Linux-узлом  ›", () -> startActivity(
            new android.content.Intent(this, OrderLabActivity.class).putExtra("lan", true))), 10);
        if (!lan) {
            roleHeading = label(this, "", 20, INK, true);
            roleHeading.setAccessibilityHeading(true);
            add(page, roleHeading, 14);
        }
        status = label(this, "", 16, INK, true);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(page, status, 18);
        clientCommand = lan ? SAVE_LOCAL : 1;
        client = action(lan ? "Сохранить учебную заявку на телефоне" : "Клиент: отправить тестовую заявку",
            () -> action(clientCommand));
        master = action(lan ? "Проверить подтверждение" : "Мастер: принять заявку", () -> action(2));
        add(page, client, 14);
        add(page, master, 8);
        if (!lan) {
            decline = action("Отклонить учебную заявку", this::declineOrRetry);
            add(page, decline, 8);
        }
        refresh = action("Обновить статус из журнала", () -> action(0));
        add(page, refresh, 8);
        if (lan) add(page, action("Подробности передачи  ›", this::showTransferDetails), 8);
        if (!lan) {
            roleSwitch = action("", this::switchLocalRole);
            add(page, roleSwitch, 8);
            renderLocalRole();
        }
        discard = action("Удалить неотправленную заявку", this::confirmDiscard);
        discard.setVisibility(View.GONE);
        add(page, discard, 8);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(scroll);
        scroll.requestApplyInsets();
        if (lan && (local.isEmpty() || !ReconnectPlan.validPeer(peer, route))) {
            status.setText("Сначала подтверди Linux-узел через QR в Карете.");
            client.setEnabled(false);
            master.setEnabled(false);
            refresh.setEnabled(false);
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("localMaster", localMaster);
        super.onSaveInstanceState(state);
    }

    private void renderLocalRole() {
        roleHeading.setText(localMaster ? "Тестовый мастер" : "Клиент");
        roleSwitch.setText(localMaster ? "Перейти к клиенту  ›" : "Перейти к тестовому мастеру  ›");
        client.setVisibility(localMaster ? View.GONE : View.VISIBLE);
        master.setVisibility(localMaster ? View.VISIBLE : View.GONE);
        decline.setVisibility(View.GONE);
    }

    private void switchLocalRole() {
        if (lan || busy || !visible) return;
        localMaster = !localMaster;
        renderLocalRole();
        action(0);
    }

    @Override protected void onResume() {
        super.onResume();
        visible = true;
        retries.reset();
        action(0);
    }

    @Override protected void onPause() {
        visible = false;
        retries.reset();
        ui.removeCallbacks(pullAck);
        super.onPause();
    }

    private boolean stillPaired() {
        if (!lan || local.isEmpty() || !ReconnectPlan.validPeer(peer, route)) return false;
        android.content.SharedPreferences trust = getSharedPreferences("lab-trust", MODE_PRIVATE);
        return peer.equals(trust.getString("peer", "")) && route.equals(trust.getString("route", ""))
            && local.equals(trust.getString("local", ""));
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

    private void declineOrRetry() {
        if (lan || !localMaster || busy || !visible) return;
        if (savedLocalMaster == OrderLabStatus.MASTER_LOCAL_DECLINED) {
            action(DECLINE_LOCAL);
        } else if (savedLocalMaster == OrderLabStatus.WAITING) {
            new android.app.AlertDialog.Builder(this)
                .setTitle("Отклонить учебную заявку?")
                .setMessage("Отказ сохранится в учебном журнале. Заменить его принятием уже нельзя.")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Отклонить", (dialog, which) -> action(DECLINE_LOCAL))
                .show();
        }
    }

    private void confirmDiscard() {
        if (!visible || busy || !stillPaired()) return;
        new android.app.AlertDialog.Builder(this)
            .setTitle("Удалить учебную заявку?")
            .setMessage("Она ещё не отправлялась. Удаление произойдёт только на этом телефоне.")
            .setNegativeButton("Оставить", null)
            .setPositiveButton("Удалить", (dialog, which) -> action(DISCARD_LOCAL))
            .show();
    }

    private void showTransferDetails() {
        if (!visible || busy || !stillPaired()) return;
        retries.reset();
        ui.removeCallbacks(pullAck);
        busy = true;
        String path = new File(getNoBackupFilesDir(), "genesis-lab").getAbsolutePath();
        WORK.execute(() -> {
            String raw = stillPaired() ? nativeSavedTransfer(path, peer, local) : null;
            OrderLabStatus.TransferDetails data = OrderLabStatus.TransferDetails.parse(raw);
            runOnUiThread(() -> {
                busy = false;
                if (!visible || isFinishing() || isDestroyed() || !stillPaired()) return;
                String message = "Локальные сведения недоступны.";
                if (data != null) {
                    String attempt = "Время попытки не сохранено.";
                    if (data.attemptMs > 0) {
                        java.util.Date when = new java.util.Date(data.attemptMs);
                        attempt = android.text.format.DateFormat.getMediumDateFormat(this).format(when)
                            + ", " + android.text.format.DateFormat.getTimeFormat(this).format(when);
                    }
                    message = data.status.caption + "\n\nПоследняя попытка: " + attempt
                        + "\n" + data.receiptCaption() + "\n" + data.decisionCaption();
                }
                new android.app.AlertDialog.Builder(this).setTitle("Подробности передачи")
                    .setMessage(message).setPositiveButton("Закрыть", null).show();
            });
        });
    }

    private void action(int command) { action(command, false); }

    private void action(int command, boolean automatic) {
        if (!visible || busy || (lan && !stillPaired())) return;
        if (!lan && command != 0) {
            if (localMaster ? (command != 2 || !savedLocalMaster.localMasterCanAccept())
                    && (command != DECLINE_LOCAL || !savedLocalMaster.localMasterCanDecline())
                : command != 1) return;
        }
        final boolean masterView = localMaster;
        ui.removeCallbacks(pullAck);
        if (!automatic) retries.userAction(command);
        busy = true;
        client.setEnabled(false);
        master.setEnabled(false);
        refresh.setEnabled(false);
        discard.setEnabled(false);
        if (roleSwitch != null) roleSwitch.setEnabled(false);
        if (decline != null) decline.setEnabled(false);
        status.setText("Проверяю журнал заявки…");
        String path = new File(getNoBackupFilesDir(), lan ? "genesis-lab" : "genesis-order-lab").getAbsolutePath();
        final String oldRoute = route;
        WORK.execute(() -> {
            String direct = lan && !stillPaired() ? null : run(path, command);
            String found = null;
            if (lan && command == OrderStatusRetry.PULL_ACK && direct == null && visible && stillPaired()) {
                found = recoverAckRoute(path, oldRoute);
            }
            final String next = found != null && !oldRoute.equals(found)
                && ReconnectPlan.validPeer(peer, found) ? found : null;
            final String result = found != null ? run(path, 0) : direct;
            // Recover the actual committed client status after a transport error.
            String current = masterView ? (command == 0 ? direct : nativeOrder(path, READ_LOCAL_MASTER))
                : result != null ? result : run(path, 0);
            OrderLabStatus saved = OrderLabStatus.read(current);
            long attemptMs = lan && stillPaired() && saved.showsAttempt()
                ? nativeSavedAttemptMs(path, peer, local) : 0;
            runOnUiThread(() -> {
                busy = false;
                if (isFinishing() || isDestroyed()) return;
                if (lan && !stillPaired()) {
                    status.setText("Сопряжение изменилось. Открой экран заново.");
                    return;
                }
                if (visible && next != null && oldRoute.equals(route) && stillPaired()
                        && getSharedPreferences("lab-trust", MODE_PRIVATE).edit()
                            .putString("route", next).commit()) {
                    route = next;
                }
                refresh.setEnabled(!lan || stillPaired());
                if (roleSwitch != null) roleSwitch.setEnabled(true);
                String message = masterView ? saved.localMasterCaption() : saved.caption;
                if (attemptMs > 0) {
                    java.util.Date when = new java.util.Date(attemptMs);
                    String date = android.text.format.DateFormat.getMediumDateFormat(this).format(when);
                    String time = android.text.format.DateFormat.getTimeFormat(this).format(when);
                    message = saved.attemptCaption + "\nПоследняя попытка: " + date + ", " + time;
                }
                if (result == null && !saved.isDecision()) {
                    if (!lan && command != 0) message += "\nОбмен не завершён. Можно повторить.";
                    else if (command == SAVE_LOCAL) message += "\nНе удалось сохранить учебную заявку.";
                    else if (command == DISCARD_LOCAL) message += "\nНе удалось удалить заявку. Удалять можно только неотправленные.";
                    else if (command == 1) message += "\nНе удалось подтвердить доставку. Проверь окно приёма на Linux.";
                    else if (command == 2) message += "\nНе удалось проверить решение мастера. Проверь окно ORDER READY на Linux.";
                }
                if (command == DISCARD_LOCAL && result != null && saved == OrderLabStatus.EMPTY)
                    message = "Неотправленная учебная заявка удалена.";
                boolean canUse = !lan || stillPaired();
                int delay = retries.takeDelay(visible, lan && canUse, saved);
                if (delay >= 0) {
                    message += "\nПроверю подтверждение ещё раз, пока открыт этот экран.";
                    ui.postDelayed(pullAck, delay);
                }
                status.setText(message);
                if (!lan) {
                    client.setEnabled(!masterView && saved.canSend);
                    savedLocalMaster = masterView ? saved : OrderLabStatus.UNAVAILABLE;
                    master.setEnabled(masterView && saved.localMasterCanAccept());
                    master.setVisibility(masterView && saved.localMasterCanAccept() ? View.VISIBLE : View.GONE);
                    boolean canDecline = masterView && saved.localMasterCanDecline();
                    decline.setEnabled(canDecline);
                    decline.setVisibility(canDecline ? View.VISIBLE : View.GONE);
                    decline.setText(saved == OrderLabStatus.MASTER_LOCAL_DECLINED
                        ? "Повторить передачу отказа" : "Отклонить учебную заявку");
                    client.setText(saved == OrderLabStatus.WAITING
                        ? "Повторить учебную передачу" : "Отправить учебную заявку");
                    master.setText(saved == OrderLabStatus.MASTER_LOCAL_ACCEPTED
                        ? "Повторить передачу решения" : "Принять учебную заявку");
                    return;
                }
                boolean canDiscard = canUse && saved == OrderLabStatus.PREPARED;
                discard.setVisibility(canDiscard ? View.VISIBLE : View.GONE);
                discard.setEnabled(canDiscard);
                client.setEnabled(canUse && saved.canSend);
                master.setEnabled(canUse && saved.canCheck);
                client.setVisibility(lan && !saved.canSend && saved.canCheck ? View.GONE : View.VISIBLE);
                clientCommand = lan && saved == OrderLabStatus.EMPTY ? SAVE_LOCAL : 1;
                if (clientCommand == SAVE_LOCAL) client.setText("Сохранить учебную заявку на телефоне");
                else if (saved == OrderLabStatus.PREPARED) client.setText("Передать заявку на Linux");
                else if (saved == OrderLabStatus.LOCAL || saved == OrderLabStatus.WAITING)
                    client.setText("Клиент: повторить передачу");
                else client.setText("Клиент: отправить тестовую заявку");
            });
        });
    }

    private String recoverAckRoute(String path, String oldRoute) {
        android.net.wifi.WifiManager wifi = (android.net.wifi.WifiManager) getApplicationContext()
            .getSystemService(WIFI_SERVICE);
        if (wifi == null) return null;
        android.net.wifi.WifiManager.MulticastLock lock = null;
        try {
            lock = wifi.createMulticastLock("microcore:order-recovery");
            lock.setReferenceCounted(false);
            lock.acquire();
            return nativeRecoverAckRoute(path, peer, oldRoute, local);
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        } finally {
            if (lock != null && lock.isHeld()) lock.release();
        }
    }

    private String run(String path, int command) {
        if (!lan) return nativeOrder(path, command == 0 && localMaster ? READ_LOCAL_MASTER : command);
        if (command == 0) return MainActivity.nativeSavedLabOrder(path, peer, local);
        return nativeLanOrder(path, peer, route, local, command);
    }
}
