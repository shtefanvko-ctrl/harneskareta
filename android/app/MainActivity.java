package org.microcore.genesis.lab;

import android.app.Activity;
import android.os.Bundle;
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

    private void exchange(boolean sending) {
        String id = peer.getText().toString().trim();
        String route = address.getText().toString().trim();
        if (!id.matches("[0-9a-fA-F]{64}") || route.isEmpty()) {
            networkStatus.setText("Введи публичный ID из строки READY и адрес с портом.");
            return;
        }
        final String dir = stateDirectory();
        add.setEnabled(false);
        pull.setEnabled(false);
        send.setEnabled(false);
        networkStatus.setText("Подключаюсь к тестовому узлу…");
        WORKER.execute(() -> {
            final String result = nativeExchange(dir, id, route, sending);
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                if (result == null) {
                    networkStatus.setText("Обмен не подтверждён. Проверь Wi-Fi, адрес и допуск; можно повторить.");
                } else {
                    networkStatus.setText(sending
                        ? ("0".equals(result) ? "Уже было сохранено на Linux" : "Linux подтвердил запись: " + result)
                        : "В журнале событий от этого узла: " + result);
                }
                add.setEnabled(true);
                pull.setEnabled(true);
                send.setEnabled(true);
            });
        });
    }

    private void refresh(boolean append) {
        add.setEnabled(false);
        pull.setEnabled(false);
        send.setEnabled(false);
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
                if (fields.length != 2) {
                    status.setText("Не удалось открыть или обновить тестовый узел. Данные не сбрасывались.");
                    return;
                }
                status.setText("Публичный ID устройства\n" + fields[0]
                    + "\n\nСохранено событий: " + fields[1]);
                add.setEnabled(true);
                pull.setEnabled(true);
                send.setEnabled(true);
            });
        });
    }
}
