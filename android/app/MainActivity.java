package org.microcore.genesis.lab;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static native String nativeStatus(String stateDirectory, boolean append);
    private TextView status;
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
        note.setText("Тестовый узел · без сети\nТолько синтетические данные");
        column.addView(note);

        status = new TextView(this);
        status.setTextIsSelectable(true);
        status.setPadding(0, padding, 0, padding);
        column.addView(status);
        add = new Button(this);
        add.setText("Записать тестовое событие");
        add.setOnClickListener(view -> refresh(true));
        column.addView(add);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(column);
        setContentView(scroll);
        refresh(false);
    }

    private void refresh(boolean append) {
        add.setEnabled(false);
        status.setText("Проверяю локальный журнал…");
        final String directory = new File(getNoBackupFilesDir(), "genesis-lab").getAbsolutePath();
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
            });
        });
    }
}
