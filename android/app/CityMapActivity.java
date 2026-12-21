package org.microcore.genesis.lab;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.os.PersistableBundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.io.InputStream;
import static org.microcore.genesis.lab.HomeStyle.*;

public final class CityMapActivity extends Activity {
    private static Bitmap picture;
    private TextView instruction, pointActions;
    private MapSurface map;
    private float selectedX = -1, selectedY = -1;

    static Bitmap bitmap(Activity activity) {
        if (picture == null) {
            try (InputStream input = activity.getAssets().open("osk-overview.png")) {
                picture = BitmapFactory.decodeStream(input);
            } catch (IOException ignored) { }
        }
        return picture;
    }

    static void source(Activity activity) {
        try { activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.openstreetmap.org/copyright"))); }
        catch (ActivityNotFoundException ignored) { }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BACK);
        getWindow().setNavigationBarColor(BACK);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BACK);
        pad(root, 16, 10);
        add(root, sectionHeader(this, "Карта Кареты", "Усть-Каменогорск", this::finish), 0);
        instruction = label(this, getIntent().getBooleanExtra("pick_destination", false)
            ? "Выбери точку назначения, затем нажми «Действия с точкой»."
            : "Усть-Каменогорск · Коснись карты, чтобы выбрать точку.", 14, MUTED, false);
        instruction.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(root, instruction, 4);
        map = new MapSurface();
        LinearLayout.LayoutParams viewport = new LinearLayout.LayoutParams(-1, 0, 1);
        viewport.topMargin = dp(this, 10);
        root.addView(map, viewport);
        TextView attribution = action("© OpenStreetMap contributors", () -> source(this));
        add(root, attribution, 0);
        LinearLayout controls = new LinearLayout(this);
        controls.addView(action("−", () -> map.zoom(.75f)), new LinearLayout.LayoutParams(dp(this,50), -2));
        controls.getChildAt(0).setContentDescription("Уменьшить карту");
        controls.addView(action("+", () -> map.zoom(1.33f)), new LinearLayout.LayoutParams(dp(this,50), -2));
        controls.getChildAt(1).setContentDescription("Увеличить карту");
        pointActions = action("Действия с точкой", this::choosePointAction);
        controls.addView(pointActions, new LinearLayout.LayoutParams(0, -2, 1));
        add(root, controls, 4);
        if (state != null) {
            selectedX = state.getFloat("x", -1);
            selectedY = state.getFloat("y", -1);
            map.zoom = Math.max(1f, Math.min(4f, state.getFloat("zoom", 1)));
            map.offsetX = state.getFloat("panX", 0);
            map.offsetY = state.getFloat("panY", 0);
        }
        updateSelection();
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(dp(this, 16) + insets.getSystemWindowInsetLeft(), dp(this, 10) + insets.getSystemWindowInsetTop(),
                dp(this, 16) + insets.getSystemWindowInsetRight(), dp(this, 10) + insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(root);
        root.requestApplyInsets();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putFloat("x", selectedX);
        state.putFloat("y", selectedY);
        state.putFloat("zoom", map.zoom);
        state.putFloat("panX", map.offsetX);
        state.putFloat("panY", map.offsetY);
        super.onSaveInstanceState(state);
    }

    private TextView action(String caption, Runnable run) {
        TextView text = label(this, caption, 14, ACCENT, true);
        text.setMinHeight(dp(this, 48));
        text.setGravity(Gravity.CENTER);
        pad(text, 7, 6);
        text.setFocusable(true);
        surface(text, PAPER, 12, BORDER, true);
        text.setOnClickListener(v -> run.run());
        return text;
    }

    private void updateSelection() {
        String destination = CityProjection.destination(selectedX, selectedY);
        pointActions.setEnabled(destination != null);
        pointActions.setAlpha(destination == null ? .55f : 1f);
        if (destination != null) instruction.setText("Выбранная точка: " + destination);
    }

    private void choosePointAction() {
        String point = CityProjection.destination(selectedX, selectedY);
        String pointUri = CityProjection.pointUri(selectedX, selectedY);
        if (point == null || pointUri == null) return;
        new AlertDialog.Builder(this)
            .setTitle("Выбранная точка")
            .setItems(new String[] {
                "Открыть точку в приложении карт",
                "Скопировать координаты",
                "Построить маршрут в Google Maps"
            }, (dialog, choice) -> {
                if (choice == 0) openPoint(pointUri);
                else if (choice == 1) copyPoint(point);
                else if (choice == 2) new AlertDialog.Builder(this)
                    .setTitle("Маршрут в Google Maps")
                    .setMessage("Для построения маршрута координаты будут переданы в Google Maps.")
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Открыть", (confirm, button) -> navigate(point))
                    .show();
            })
            .setNegativeButton("Отмена", null)
            .show();
    }

    private void openPoint(String pointUri) {
        Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(pointUri));
        try {
            if (view.resolveActivity(getPackageManager()) != null) {
                startActivity(Intent.createChooser(view, "Открыть точку: передать координаты выбранной карте"));
                return;
            }
        } catch (ActivityNotFoundException ignored) { }
        message("Нет приложения для открытия точки. Можно скопировать координаты.");
    }

    private void copyPoint(String point) {
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        if (clipboard == null) {
            message("Буфер обмена недоступен.");
            return;
        }
        ClipData clip = ClipData.newPlainText("Координаты точки", point);
        PersistableBundle extras = new PersistableBundle();
        extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
        clip.getDescription().setExtras(extras);
        clipboard.setPrimaryClip(clip);
        if (Build.VERSION.SDK_INT < 33) message("Координаты скопированы.");
    }

    private void message(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private void navigate(String destination) {
        Uri uri = Uri.parse("https://www.google.com/maps/dir/").buildUpon()
            .appendQueryParameter("api", "1").appendQueryParameter("destination", destination)
            .appendQueryParameter("travelmode", "driving").appendQueryParameter("dir_action", "navigate").build();
        try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); }
        catch (ActivityNotFoundException e) { message("Не удалось открыть маршрут. Можно скопировать координаты."); }
    }

    private final class MapSurface extends View {
        private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF bounds = new RectF();
        private float zoom = 1, offsetX, offsetY, startX, startY, recentX, recentY;
        private boolean dragging, pinching;
        private final ScaleGestureDetector scaleDetector;
        private final Bitmap image = bitmap(CityMapActivity.this);

        MapSurface() {
            super(CityMapActivity.this);
            setContentDescription("Карта Усть-Каменогорска. Выбрать точку здесь.");
            setFocusable(true);
            setClickable(true);
            scaleDetector = new ScaleGestureDetector(getContext(), new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector detector) {
                    zoom(detector.getScaleFactor());
                    return true;
                }
            });
            scaleDetector.setQuickScaleEnabled(false);
        }

        void zoom(float factor) {
            zoom = Math.max(1, Math.min(4, zoom * factor));
            if (zoom == 1) { offsetX = 0; offsetY = 0; }
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.drawColor(0xffecede3);
            if (image == null) {
                brush.setColor(MUTED);
                brush.setTextSize(dp(getContext(), 16));
                canvas.drawText("Подложка карты недоступна", dp(getContext(), 12), dp(getContext(), 30), brush);
                return;
            }
            float scale = zoom * Math.min((float)getWidth()/image.getWidth(), (float)getHeight()/image.getHeight());
            float w = scale * image.getWidth(), h = scale * image.getHeight();
            offsetX = Math.max(-w/2, Math.min(w/2, offsetX));
            offsetY = Math.max(-h/2, Math.min(h/2, offsetY));
            float x = (getWidth()-w)/2 + offsetX, y = (getHeight()-h)/2 + offsetY;
            bounds.set(x, y, x+w, y+h);
            canvas.drawBitmap(image, null, bounds, brush);
            if (CityProjection.destination(selectedX, selectedY) != null) {
                float imx = x + selectedX*w, imy = y + selectedY*h;
                brush.setColor(0xffffffff);
                canvas.drawCircle(imx, imy, dp(getContext(), 11), brush);
                brush.setColor(ACCENT);
                canvas.drawCircle(imx, imy, dp(getContext(), 7), brush);
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            scaleDetector.onTouchEvent(event);
            float x = event.getX(), y = event.getY();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    recentX = startX = x; recentY = startY = y; dragging = false; pinching = false; return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                    pinching = true; return true;
                case MotionEvent.ACTION_MOVE:
                    if (pinching) return true;
                    if (Math.hypot(x-startX, y-startY) > dp(getContext(), 6)) dragging = true;
                    if (dragging && zoom > 1) { offsetX += x-recentX; offsetY += y-recentY; invalidate(); }
                    recentX = x; recentY = y; return true;
                case MotionEvent.ACTION_UP:
                    if (!dragging && !pinching && bounds.contains(x, y)) {
                        selectedX = (x - bounds.left) / bounds.width();
                        selectedY = (y - bounds.top) / bounds.height();
                        updateSelection();
                        invalidate();
                        performClick();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    dragging = false; return true;
                default: return true;
            }
        }

        @Override public boolean performClick() {
            super.performClick();
            return true;
        }
    }
}
