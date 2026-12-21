package org.microcore.genesis.lab;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.Manifest;
import android.widget.Toast;
import java.util.TreeSet;
import java.util.Set;
import java.util.Arrays;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.content.SharedPreferences;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static native String nativeStatus(String stateDirectory, boolean append);
    private static native String nativeExchange(String stateDirectory, String peer, String address, boolean sending);
    private TextView status;
    private TextView networkStatus;
    private Button pull;
    private Button send;
    private EditText peer;
    private EditText address;
    private Button add;
    private LinearLayout platforms;
    private static final int SCAN = 40;
    private static final int CAMERA = 41;
    private static final String[] OPEN_SITES = {"kareta.kz", "vseuslugi.kz", "electric.kz"};
    private Button trust;
    private Button forget;
    private TextView autoStatus;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ReconnectPlan retry = new ReconnectPlan();
    private final Runnable reconnect = this::autoPull;
    private boolean visible;
    private boolean busy;
    private String localId;
    private String trustedId;
    private String trustedRoute;
    private long generation;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        column.setPadding(padding, padding * 2, padding, padding);

        TextView title = new TextView(this);
        title.setText("MicroCore Genesis");
        title.setTextSize(26);
        column.addView(title);
        TextView catalogue = new TextView(this);
        catalogue.setText("Открытые площадки");
        catalogue.setTextSize(20);
        column.addView(catalogue);
        Button scan = new Button(this);
        scan.setText("Сканировать QR");
        scan.setOnClickListener(view -> startScan());
        column.addView(scan);
        platforms = new LinearLayout(this);
        platforms.setOrientation(LinearLayout.VERTICAL);
        column.addView(platforms);
        renderPlatforms();
        TextView note = new TextView(this);
        note.setText("Тестовый узел · ручное подключение по Wi-Fi\nТолько синтетические данные");
        column.addView(note);

        status = new TextView(this);
        status.setTextIsSelectable(true);
        status.setPadding(0, padding, 0, padding);
        column.addView(status);
        add = new Button(this);
        add.setText("Записать тестовое событие");
        add.setOnClickListener(view -> refresh(true));
        column.addView(add);

        peer = field("Публичный ID Linux-узла", 64);
        address = field("IPv4 и UDP-порт, например 192.168.1.10:9933", 21);
        column.addView(peer);
        column.addView(address);
        networkStatus = new TextView(this);
        pull = new Button(this);
        pull.setText("Получить тестовое событие");
        pull.setOnClickListener(view -> exchange(false));
        column.addView(pull);
        send = new Button(this);
        send.setText("Отправить тестовое событие");
        send.setOnClickListener(view -> exchange(true));
        column.addView(send);
        column.addView(networkStatus);
        trust = new Button(this);
        trust.setText("Доверять узлу и подключаться автоматически");
        trust.setOnClickListener(view -> saveTrust());
        column.addView(trust);
        forget = new Button(this);
        forget.setText("Отключить автоподключение");
        forget.setOnClickListener(view -> clearTrust());
        column.addView(forget);
        autoStatus = new TextView(this);
        autoStatus.setText("Автоподключение выключено");
        column.addView(autoStatus);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(column);
        setContentView(scroll);
        refresh(false);
    }

    private EditText field(String hint, int length) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setFilters(new InputFilter[] {new InputFilter.LengthFilter(length)});
        field.setHint(hint);
        return field;
    }

    private String stateDirectory() {
        return new File(getNoBackupFilesDir(), "genesis-lab").getAbsolutePath();
    }

    private SharedPreferences sitesPrefs() {
        return getSharedPreferences("platforms", MODE_PRIVATE);
    }

    private Set<String> addedSites() {
        return new TreeSet<>(sitesPrefs().getStringSet("domains", new TreeSet<>()));
    }

    private void renderPlatforms() {
        platforms.removeAllViews();
        Set<String> added = addedSites();
        for (String host : OPEN_SITES) showPlatform(host, false);
        for (String host : added) {
            if (!Arrays.asList(OPEN_SITES).contains(host)) showPlatform(host, true);
        }
    }

    private void showPlatform(String domain, boolean removable) {
        Button button = new Button(this);
        button.setText(domain);
        button.setAllCaps(false);
        button.setOnClickListener(view -> {
            // A separate explicit tap, never a navigation directly from the QR.
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://" + domain + "/")));
            } catch (android.content.ActivityNotFoundException e) {
                Toast.makeText(this, "На устройстве нет браузера", Toast.LENGTH_SHORT).show();
            }
        });
        if (removable) button.setOnLongClickListener(view -> {
            new AlertDialog.Builder(this).setTitle("Убрать " + domain + "?")
                .setNegativeButton("Отмена", null).setPositiveButton("Убрать", (dialog, which) -> {
                    Set<String> added = addedSites();
                    added.remove(domain);
                    if (sitesPrefs().edit().putStringSet("domains", added).commit()) renderPlatforms();
                    else Toast.makeText(this, "Не удалось изменить список", Toast.LENGTH_SHORT).show();
                }).show();
            return true;
        });
        platforms.addView(button);
    }

    private void startScan() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA);
            return;
        }
        startActivityForResult(new Intent(this, ScanActivity.class), SCAN);
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(code, permissions, grants);
        if (code == CAMERA && grants.length == 1 && grants[0] == PackageManager.PERMISSION_GRANTED) startScan();
    }

    @Override public void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != SCAN || result != RESULT_OK) return;
        QrInvite invite = QrInvite.parse(data == null ? null : data.getStringExtra("qr"));
        if (invite == null) {
            new AlertDialog.Builder(this).setMessage("Этот QR не является площадкой HTTPS или приглашением MicroCore LAN.")
                .setPositiveButton("Понятно", null).show();
        } else if (invite.domain != null) {
            new AlertDialog.Builder(this).setTitle("Добавить " + invite.domain + "?")
                .setMessage("Площадка откроется только по нажатию. Контакты, заказы и история не передаются.")
                .setNegativeButton("Отмена", null).setPositiveButton("Добавить", (dialog, which) -> {
                    Set<String> added = addedSites();
                    if (Arrays.asList(OPEN_SITES).contains(invite.domain) || added.contains(invite.domain)) {
                        Toast.makeText(this, "Уже в списке", Toast.LENGTH_SHORT).show();
                    } else if (added.size() >= 32 || !sitesPrefs().edit().putStringSet("domains", append(added, invite.domain)).commit()) {
                        Toast.makeText(this, "Не удалось добавить площадку", Toast.LENGTH_SHORT).show();
                    } else renderPlatforms();
                }).show();
        } else {
            new AlertDialog.Builder(this).setTitle("Тестовый Linux-узел")
                .setMessage(invite.route + "\nПубличный ID: " + invite.peer
                    + "\nQR заполнит поля; доверие и соединение включаются отдельной кнопкой.")
                .setNegativeButton("Отмена", null).setPositiveButton("Подставить", (dialog, which) -> {
                    peer.setText(invite.peer);
                    address.setText(invite.route);
                }).show();
        }
    }

    private static Set<String> append(Set<String> sites, String domain) {
        sites.add(domain);
        return sites;
    }

    @Override
    protected void onStart() {
        super.onStart();
        visible = true;
        schedule(0);
    }

    @Override
    protected void onStop() {
        visible = false;
        generation++;
        handler.removeCallbacks(reconnect);
        super.onStop();
    }

    private SharedPreferences trustPrefs() {
        return getSharedPreferences("lab-trust", MODE_PRIVATE);
    }

    private void loadTrust() {
        SharedPreferences prefs = trustPrefs();
        String id = prefs.getString("peer", "");
        String route = prefs.getString("route", "");
        if (localId.equals(prefs.getString("local", "")) && ReconnectPlan.validPeer(id, route)) {
            trustedId = id;
            trustedRoute = route;
            peer.setText(id);
            address.setText(route);
            autoStatus.setText("Сохранён доверенный узел: " + route);
        }
    }

    private void saveTrust() {
        String id = peer.getText().toString().trim();
        String route = address.getText().toString().trim();
        if (localId == null || !ReconnectPlan.validPeer(id, route) || id.equalsIgnoreCase(localId)) {
            autoStatus.setText("Проверь ID другого узла и его частный IPv4:порт.");
            return;
        }
        if (!trustPrefs().edit().putString("peer", id).putString("route", route)
                .putString("local", localId).commit()) {
            autoStatus.setText("Не удалось сохранить узел.");
            return;
        }
        trustedId = id;
        trustedRoute = route;
        generation++;
        retry.reset();
        autoStatus.setText("Сохранён доверенный узел: " + route);
        controls();
        schedule(0);
    }

    private void clearTrust() {
        if (!trustPrefs().edit().clear().commit()) {
            autoStatus.setText("Не удалось удалить узел. Закрой приложение, чтобы остановить попытки.");
            return;
        }
        generation++;
        handler.removeCallbacks(reconnect);
        trustedId = null;
        trustedRoute = null;
        retry.reset();
        autoStatus.setText("Автоподключение выключено");
        controls();
    }

    private void schedule(long delay) {
        handler.removeCallbacks(reconnect);
        if (visible && !busy && localId != null && trustedId != null) {
            handler.postDelayed(reconnect, delay);
        }
    }

    private void autoPull() {
        if (visible && !busy && trustedId != null) {
            runExchange(trustedId, trustedRoute, false, true);
        }
    }

    private void controls() {
        boolean enabled = !busy && localId != null;
        add.setEnabled(enabled);
        pull.setEnabled(enabled);
        send.setEnabled(enabled);
        trust.setEnabled(enabled);
        forget.setEnabled(trustedId != null);
    }

    private void exchange(boolean sending) {
        String id = peer.getText().toString().trim();
        String route = address.getText().toString().trim();
        if (!ReconnectPlan.validPeer(id, route)) {
            networkStatus.setText("Введи публичный ID из строки READY и частный IPv4:порт.");
            return;
        }
        runExchange(id, route, sending, false);
    }

    private void runExchange(String id, String route, boolean sending, boolean automatic) {
        final String dir = stateDirectory();
        final long ticket = generation;
        busy = true;
        controls();
        handler.removeCallbacks(reconnect);
        TextView label = automatic ? autoStatus : networkStatus;
        label.setText("Подключаюсь к тестовому узлу…");
        WORKER.execute(() -> {
            final String result = nativeExchange(dir, id, route, sending);
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                busy = false;
                controls();
                if (!visible || ticket != generation) {
                    schedule(0);
                    return;
                }
                if (automatic) {
                    label.setText(result == null
                        ? "Связи нет. Повторю, пока экран открыт."
                        : "Связь подтверждена: " + route + ". Получено событий: " + result);
                    schedule(retry.after(result != null));
                } else {
                    if (result == null) {
                        label.setText("Обмен не подтверждён. Проверь Wi-Fi, адрес и допуск.");
                    } else {
                        label.setText(sending
                            ? ("0".equals(result) ? "Уже было сохранено на Linux" : "Linux подтвердил запись: " + result)
                            : "В журнале событий от этого узла: " + result);
                    }
                    schedule(2000);
                }
            });
        });
    }

    private void refresh(boolean append) {
        busy = true;
        controls();
        status.setText("Проверяю локальный журнал…");
        final String directory = stateDirectory();
        WORKER.execute(() -> {
            String result = null;
            try {
                System.loadLibrary("microcore_android");
                result = nativeStatus(directory, append);
            } catch (LinkageError error) {
                // Keep the write action disabled if the bundled ABI cannot load.
            }
            final String[] fields = result == null ? new String[0] : result.split("\n", -1);
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                busy = false;
                if (fields.length != 2) {
                    localId = null;
                    controls();
                    status.setText("Не удалось открыть или обновить тестовый узел. Данные не сбрасывались.");
                    return;
                }
                status.setText("Публичный ID устройства\n" + fields[0]
                    + "\n\nСохранено событий: " + fields[1]);
                if (localId == null) {
                    localId = fields[0];
                    loadTrust();
                }
                controls();
                schedule(0);
            });
        });
    }
}
