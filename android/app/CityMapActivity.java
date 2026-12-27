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

final class CityMapPane {
    private final Activity host;
    private LinearLayout root;
    private boolean route;
    private final KaretaModal sourceModal;
    CityMapPane(Activity host){this.host=host;this.sourceModal=new KaretaModal(host);}
    private TextView instruction, pointActions;
    private MapSurface map;
    private float selectedX = -1, selectedY = -1;

    // The attribution is bound to the verified map at the moment of opening.
    // Never imply that the compact APK has map data when no asset is selected.
    static void source(KaretaModal modal,CatalogMapAsset asset) {
        if(asset==null){
            modal.show("pin","Источник карты","",
                new KaretaModal.Action("bell","Карта недоступна",
                    "Проверенная карта пока недоступна.",null));
        }else{
            modal.show("pin","Источник карты","Данные карты на момент открытия",
                new KaretaModal.Action("pin","Снимок карты",asset.source,null),
                new KaretaModal.Action("orders","Лицензия и источник",asset.attribution,null));
        }
    }

    View create(boolean pickDestination,Bundle state) {
        route=pickDestination;
        root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ThemeStore.background(root.getContext(),BACK));
        pad(root,16,6);
        instruction = label(host, route
            ? "Выбери точку назначения, затем нажми «Действия с точкой»."
            : "Усть-Каменогорск · Коснись карты, чтобы выбрать точку.", 14, MUTED, false);
        instruction.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(root, instruction, 4);
        map = new MapSurface();
        LinearLayout.LayoutParams viewport = new LinearLayout.LayoutParams(-1, 0, 1);
        viewport.topMargin = dp(host, 10);
        root.addView(map, viewport);
        TextView attribution = action("© OpenStreetMap contributors", () -> source(sourceModal,map.asset));
        add(root, attribution, 0);
        LinearLayout controls = new LinearLayout(host);
        controls.addView(action("−", () -> map.zoom(.75f)), new LinearLayout.LayoutParams(dp(host,50), -2));
        controls.getChildAt(0).setContentDescription("Уменьшить карту");
        controls.addView(action("+", () -> map.zoom(1.33f)), new LinearLayout.LayoutParams(dp(host,50), -2));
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
        return root;
    }

    View view(){return root;}

    void setRoute(boolean value){
        route=value;
        if(instruction!=null){
            instruction.setText(route?"Выбери точку назначения, затем нажми «Действия с точкой».":"Усть-Каменогорск · Коснись карты, чтобы выбрать точку.");
            updateSelection();
        }
    }

    void saveState(Bundle state){
        state.putFloat("x",selectedX);
        state.putFloat("y",selectedY);
        if(map!=null){
            state.putFloat("zoom",map.zoom);
            state.putFloat("panX",map.offsetX);
            state.putFloat("panY",map.offsetY);
        }
    }

    private TextView action(String caption, Runnable run) {
        TextView text = label(host, caption, 14, ACCENT, true);
        text.setMinHeight(dp(host, 48));
        text.setGravity(Gravity.CENTER);
        pad(text, 7, 6);
        text.setFocusable(true);
        surface(text, PAPER, 12, BORDER, true);
        text.setOnClickListener(v -> run.run());
        return text;
    }

    private void updateSelection() {
        String destination = map!=null&&map.asset!=null?CityProjection.destination(selectedX, selectedY):null;
        pointActions.setEnabled(destination != null);
        pointActions.setAlpha(destination == null ? .55f : 1f);
        if (destination != null) instruction.setText("Выбранная точка: " + destination);
        else if(map!=null&&map.asset==null)instruction.setText("Проверенная карта пока недоступна. Выбор координат отключён.");
        else instruction.setText(route?"Выбери точку назначения, затем нажми «Действия с точкой».":"Усть-Каменогорск · Коснись карты, чтобы выбрать точку.");
    }

    private void choosePointAction() {
        if(map==null||map.asset==null)return;
        String point = CityProjection.destination(selectedX, selectedY);
        String pointUri = CityProjection.pointUri(selectedX, selectedY);
        if (point == null || pointUri == null) return;
        new AlertDialog.Builder(host)
            .setTitle("Выбранная точка")
            .setItems(new String[] {
                "Открыть точку в установленном приложении карт",
                "Скопировать координаты"
            }, (dialog, choice) -> {
                if(map==null||map.asset==null)return;
                if (choice == 0) openPoint(pointUri);
                else if (choice == 1) copyPoint(point);

            })
            .setNegativeButton("Отмена", null)
            .show();
    }

    private void openPoint(String pointUri) {
        Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(pointUri));
        try {
            if (view.resolveActivity(host.getPackageManager()) != null) {
                host.startActivity(Intent.createChooser(view, "Открыть точку: передать координаты выбранной карте"));
                return;
            }
        } catch (ActivityNotFoundException ignored) { }
        message("Нет приложения для открытия точки. Можно скопировать координаты.");
    }

    private void copyPoint(String point) {
        ClipboardManager clipboard = host.getSystemService(ClipboardManager.class);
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
        Toast.makeText(host, text, Toast.LENGTH_SHORT).show();
    }

    private final class MapSurface extends View {
        private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF bounds = new RectF();
        private final int emptyPaper,emptyText;
        private float zoom = 1, offsetX, offsetY, startX, startY, recentX, recentY;
        private boolean dragging, pinching;
        private final ScaleGestureDetector scaleDetector;
        private CatalogMapAsset asset;
        private final CatalogMapAsset.Binding binding;

        MapSurface() {
            super(host);
            emptyPaper=ThemeStore.current(host)==ThemePalette.Theme.BRAND?0xffecede3:ThemeStore.background(host,PAPER);emptyText=ThemeStore.foreground(host,MUTED);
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
            binding=new CatalogMapAsset.Binding(this,null,a->{asset=a;bounds.setEmpty();if(pointActions!=null)updateSelection();invalidate();});
        }

        @Override protected void onAttachedToWindow(){super.onAttachedToWindow();binding.refresh();}
        @Override protected void onDetachedFromWindow(){binding.clear();super.onDetachedFromWindow();}
        @Override protected void onWindowVisibilityChanged(int visible){super.onWindowVisibilityChanged(visible);if(binding!=null){if(visible==VISIBLE)binding.refresh();else binding.clear();}}

        void zoom(float factor) {
            zoom = Math.max(1, Math.min(4, zoom * factor));
            if (zoom == 1) { offsetX = 0; offsetY = 0; }
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.drawColor(asset==null?emptyPaper:0xffecede3);
            if (asset == null) {
                bounds.setEmpty();
                brush.setColor(emptyText);
                brush.setTextSize(dp(getContext(), 16));
                canvas.drawText("Подложка карты недоступна", dp(getContext(), 12), dp(getContext(), 30), brush);
                return;
            }
            Bitmap image=asset.image;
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
            if(asset==null)return false;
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
