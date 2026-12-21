package org.microcore.genesis.lab;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

final class CatalogStore extends SQLiteOpenHelper {
    static final String KARETA = "kareta.kz";
    private static final int MAX_RESPONSE = 512 * 1024;
    private static final long FRESH_MS = 30 * 60 * 1000L;
    private static final ExecutorService READ = Executors.newSingleThreadExecutor();
    private static final ExecutorService REFRESH = Executors.newSingleThreadExecutor();
    private static CatalogStore instance;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ArrayList<Done> waiting = new ArrayList<>();
    private boolean fetching;

    interface Read { void result(CatalogSnapshot snapshot); }
    interface Done { void result(boolean success); }

    static synchronized CatalogStore get(Context context) {
        if (instance == null) instance = new CatalogStore(context.getApplicationContext());
        return instance;
    }

    private CatalogStore(Context context) {
        super(context, "public-catalog.db", null, 1);
        setWriteAheadLoggingEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE snapshots (source TEXT PRIMARY KEY NOT NULL, fetched INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE cards (source TEXT NOT NULL, section TEXT NOT NULL, id TEXT NOT NULL, "
            + "position INTEGER NOT NULL, title TEXT NOT NULL, detail TEXT NOT NULL, PRIMARY KEY (source, section, id))");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("Catalog migration required");
    }

    void read(String source, Read callback) {
        READ.execute(() -> {
            CatalogSnapshot cached = null;
            try { cached = readNow(source); } catch (RuntimeException ignored) { }
            final CatalogSnapshot result = cached;
            ui.post(() -> callback.result(result));
        });
    }

    // Called on the main thread. Home prefetch and catalog refresh share one request.
    void refreshKareta(boolean force, Done callback) {
        if (callback != null) waiting.add(callback);
        if (fetching) return;
        fetching = true;
        REFRESH.execute(() -> {
            boolean success;
            try {
                CatalogSnapshot old = readNow(KARETA);
                long age = old == null ? -1 : System.currentTimeMillis() - old.fetched;
                if (force || age < 0 || age >= FRESH_MS) {
                    String services = download("services.catalog");
                    String providers = download("masters.catalog&type=all");
                    store(KARETA, CatalogSnapshot.fromPublic(services, providers, System.currentTimeMillis()));
                }
                success = true;
            } catch (Exception failure) {
                // Never replace a valid cache with an unsuccessful or incomplete response.
                success = false;
            }
            final boolean updated = success;
            ui.post(() -> {
                fetching = false;
                ArrayList<Done> completed = new ArrayList<>(waiting);
                waiting.clear();
                for (Done done : completed) done.result(updated);
            });
        });
    }

    private CatalogSnapshot readNow(String source) {
        SQLiteDatabase db = getReadableDatabase();
        // One query provides an atomic view of snapshot metadata and its rows, including an empty snapshot.
        String sql = "SELECT s.fetched, c.section, c.id, c.title, c.detail FROM snapshots s LEFT JOIN cards c"
            + " ON c.source = s.source WHERE s.source = ? ORDER BY c.position";
        try (Cursor rows = db.rawQuery(sql, new String[] {source})) {
            if (!rows.moveToFirst()) return null;
            long fetched = rows.getLong(0);
            ArrayList<CatalogSnapshot.Card> cards = new ArrayList<>();
            do {
                if (!rows.isNull(1)) cards.add(new CatalogSnapshot.Card(rows.getString(1), rows.getString(2),
                    rows.getString(3), rows.getString(4)));
            } while (rows.moveToNext());
            return new CatalogSnapshot(fetched, cards);
        }
    }

    private void store(String source, CatalogSnapshot snapshot) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("cards", "source = ?", new String[] {source});
            int position = 0;
            for (CatalogSnapshot.Card card : snapshot.cards) {
                ContentValues values = new ContentValues();
                values.put("source", source);
                values.put("section", card.section);
                values.put("id", card.id);
                values.put("position", position++);
                values.put("title", card.title);
                values.put("detail", card.detail);
                db.insertOrThrow("cards", null, values);
            }
            ContentValues stamp = new ContentValues();
            stamp.put("source", source);
            stamp.put("fetched", snapshot.fetched);
            if (db.insertWithOnConflict("snapshots", null, stamp, SQLiteDatabase.CONFLICT_REPLACE) < 0) {
                throw new IllegalStateException("Snapshot not committed");
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    private static String download(String publicAction) throws Exception {
        URL url = new URL("https://" + KARETA + "/api/db.php?action=" + publicAction);
        HttpsURLConnection conn = (HttpsURLConnection) url.openConnection();
        conn.setInstanceFollowRedirects(false);
        conn.setConnectTimeout(6000);
        conn.setReadTimeout(10000);
        conn.setUseCaches(false);
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("Cookie", "");
        long expires = SystemClock.elapsedRealtime() + 25000;
        try {
            if (conn.getResponseCode() != 200 || conn.getContentLengthLong() > MAX_RESPONSE) {
                throw new IOException("Public catalog HTTP response rejected");
            }
            String type = conn.getContentType();
            if (type == null || !type.split(";", 2)[0].trim().equalsIgnoreCase("application/json")) {
                throw new IOException("Expected public JSON");
            }
            try (InputStream body = conn.getInputStream()) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int count;
                while ((count = body.read(buffer)) != -1) {
                    if (output.size() + count > MAX_RESPONSE || SystemClock.elapsedRealtime() > expires) {
                        throw new IOException("Public catalog exceeded read budget");
                    }
                    output.write(buffer, 0, count);
                }
                return new String(output.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally { conn.disconnect(); }
    }
}
