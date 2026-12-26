package org.microcore.genesis.lab;

import android.app.Activity;
import android.app.Dialog;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.io.*;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Manual selection from the signed local reference. Explicit text entry remains available. */
final class CityPicker {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static final int LIMIT=40;
    static final class Selection {
        final String name,region,katoCode;final long geonameId;
        Selection(String name,String region,long geonameId){this(name,region,geonameId,"");}
        Selection(String name,String region,long geonameId,String katoCode){this.name=name;this.region=region;this.geonameId=geonameId;this.katoCode=katoCode;}
    }
    private final Activity host;private final Consumer<Selection> accept;
    private final Handler ui=new Handler(Looper.getMainLooper());private final RegistryQueryEpoch epoch=new RegistryQueryEpoch();
    private Dialog dialog;private EditText input;private LinearLayout results;private TextView state;private Runnable pending;private final CatalogReaderBridge bridge;
    private KatoCityIndex kato;private boolean allPlaces,consumed,showSource;private final Runnable automatic;
    private TextView citiesMode,placesMode;
    CityPicker(Activity host,Consumer<Selection> accept,Runnable automatic){this.host=host;this.accept=accept;this.automatic=automatic;bridge=new CatalogReaderBridge(host);}
    boolean isShowing(){return dialog!=null&&dialog.isShowing();}
    void dismiss(){if(dialog!=null)dialog.dismiss();}
    void show(String initial){
        if(isShowing()||host.isFinishing()||host.isDestroyed())return;
        allPlaces=false;consumed=false;showSource=false;
        try(InputStream source=host.getAssets().open(KatoCityIndex.ASSET)){kato=KatoCityIndex.read(source);}catch(IOException e){kato=null;}
        dialog=new Dialog(host);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout outer=new FrameLayout(host);outer.setClipChildren(false);pad(outer,6,6);
        LinearLayout content=new LinearLayout(host);content.setOrientation(LinearLayout.VERTICAL);
        content.setClipChildren(true);content.setClipToPadding(true);DashboardSurface.card(content,24,false);pad(content,12,10);
        LinearLayout heading=new LinearLayout(host);heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.addView(new HomeStyle.Icon(host,"pin",ACCENT),new LinearLayout.LayoutParams(dp(host,36),dp(host,36)));
        TextView title=label(host,"Выбрать город",20,INK,true);title.setAccessibilityHeading(true);pad(title,6,0);
        heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));add(content,heading,0);
        if(initial!=null&&!initial.isEmpty())add(content,label(host,"Выбран: "+initial,12,MUTED,false),2);
        LinearLayout search=new LinearLayout(host);search.setGravity(Gravity.CENTER_VERTICAL);DashboardSurface.card(search,18,false);pad(search,8,0);
        search.addView(new HomeStyle.Icon(host,"search",MUTED),new LinearLayout.LayoutParams(dp(host,26),dp(host,26)));
        input=new EditText(host);input.setSingleLine(true);input.setTextSize(15);input.setTextColor(ThemeStore.foreground(host,INK));input.setHintTextColor(ThemeStore.foreground(host,MUTED));input.setHint("Город или регион");
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});input.setBackgroundColor(android.graphics.Color.TRANSPARENT);input.setMinHeight(dp(host,48));
        search.addView(input,new LinearLayout.LayoutParams(0,-2,1));add(content,search,8);
        LinearLayout modes=new LinearLayout(host);modes.setClipChildren(false);modes.setClipToPadding(false);
        citiesMode=mode("Города",()->switchMode(false));placesMode=mode("Все места",()->switchMode(true));
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-2,1),right=new LinearLayout.LayoutParams(0,-2,1);right.leftMargin=dp(host,8);
        modes.addView(citiesMode,left);modes.addView(placesMode,right);add(content,modes,8);paintModes();
        state=label(host,"",12,MUTED,false);add(content,state,6);
        state.setOnClickListener(v->{if(allPlaces||kato==null)return;showSource=!showSource;updateSource(kato.search(input.getText().toString()).size());});
        // A hard clipping viewport prevents elevated tactile rows from painting across the fixed footer.
        FrameLayout viewport=new FrameLayout(host){
            @Override protected void dispatchDraw(android.graphics.Canvas canvas){
                int saved=canvas.save();
                canvas.clipRect(0,0,getWidth(),getHeight());
                super.dispatchDraw(canvas);
                canvas.restoreToCount(saved);
            }
        };
        viewport.setClipChildren(true);viewport.setClipToPadding(true);
        ScrollView scroll=new ScrollView(host);scroll.setClipToPadding(true);scroll.setClipChildren(true);
        results=new LinearLayout(host);results.setOrientation(LinearLayout.VERTICAL);results.setClipChildren(true);results.setClipToPadding(true);pad(results,4,4);
        scroll.addView(results);viewport.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        content.addView(viewport,new LinearLayout.LayoutParams(-1,0,1));
        View locate=choiceRow("route","Определить автоматически","",()->{
            if(consumed)return;consumed=true;dialog.dismiss();if(automatic!=null)automatic.run();
        });add(content,locate,4);
        View manual=choiceRow("pin","Сохранить введённое","",()->{
            String clean=CatalogSnapshot.query(input.getText().toString());if(clean.isEmpty()){input.setError("Укажите название");return;}choose(new Selection(clean,"",0));
        });add(content,manual,5);
        TextView close=label(host,"Закрыть",14,ACCENT,true);close.setGravity(Gravity.CENTER);close.setMinHeight(dp(host,48));DashboardSurface.card(close,16,true);close.setOnClickListener(v->dialog.dismiss());add(content,close,5);
        outer.addView(content,new FrameLayout.LayoutParams(-1,-1));dialog.setContentView(outer);
        // On narrow phones keep the input and at least the result viewport while the IME is visible.
        final boolean[] compact={false};
        outer.getViewTreeObserver().addOnGlobalLayoutListener(()->{
            if(!isShowing())return;
            android.view.WindowInsets insets=outer.getRootWindowInsets();
            boolean ime=false;
            if(Build.VERSION.SDK_INT>=30&&insets!=null)ime=insets.isVisible(android.view.WindowInsets.Type.ime());
            else if(input.hasFocus()){
                android.graphics.Rect visible=new android.graphics.Rect();outer.getWindowVisibleDisplayFrame(visible);
                ime=host.getResources().getDisplayMetrics().heightPixels-visible.bottom>dp(host,130);
            }
            if(compact[0]==ime)return;compact[0]=ime;int visibility=ime?View.GONE:View.VISIBLE;
            Window current=dialog.getWindow();
            if(current!=null){
                int[] safe=safeDialogSize();
                android.graphics.Rect frame=new android.graphics.Rect();outer.getWindowVisibleDisplayFrame(frame);
                int height=ime&&frame.height()>0?Math.min(safe[1],CityDialogMetrics.extent(frame.height(),0,0,dp(host,8),dp(host,680))):safe[1];
                current.setLayout(safe[0],height);
                ThemeStore.dialogBars(current,host);
            }
            heading.setVisibility(visibility);modes.setVisibility(visibility);locate.setVisibility(visibility);
            manual.setVisibility(visibility);close.setVisibility(visibility);
        });
        dialog.setOnDismissListener(d->{epoch.advance();if(pending!=null)ui.removeCallbacks(pending);
            if(!host.isFinishing()&&!host.isDestroyed())host.getWindow().getDecorView().post(()->{
                if(host.hasWindowFocus()&&!host.isFinishing()&&!host.isDestroyed())ThemeStore.bars(host);
            });
        });
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){epoch.advance();if(pending!=null)ui.removeCallbacks(pending);if(allPlaces){results.removeAllViews();state.setText("Ищу в справочнике…");pending=()->load();ui.postDelayed(pending,250);}else renderKato();}public void afterTextChanged(Editable e){}});
        content.setFocusableInTouchMode(true);content.requestFocus();
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);window.setDimAmount(ThemeStore.dialogDim(host));window.setGravity(Gravity.CENTER);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            ThemeStore.dialogBars(window,host);
        }
        dialog.show();
        if(window!=null){int[] safe=safeDialogSize();window.setLayout(safe[0],safe[1]);ThemeStore.dialogBars(window,host);
            outer.post(()->{if(isShowing()&&dialog.getWindow()==window)ThemeStore.dialogBars(window,host);});
        }
        renderKato();
    }
    private int[] safeDialogSize(){
        // Display configuration height alone can include the Android navigation strip.
        // Size an explicitly centered floating window inside real system-bar/cutout bounds.
        android.util.DisplayMetrics display=host.getResources().getDisplayMetrics();
        int width=display.widthPixels,height=display.heightPixels,left=0,right=0,top=dp(host,24),bottom=dp(host,48);
        if(Build.VERSION.SDK_INT>=30){
            WindowMetrics metrics=host.getWindowManager().getCurrentWindowMetrics();
            width=metrics.getBounds().width();height=metrics.getBounds().height();
            android.graphics.Insets bars=metrics.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            left=bars.left;right=bars.right;top=bars.top;bottom=bars.bottom;
        }else{
            WindowInsets bars=host.getWindow().getDecorView().getRootWindowInsets();
            if(bars!=null){left=bars.getStableInsetLeft();right=bars.getStableInsetRight();top=bars.getStableInsetTop();bottom=bars.getStableInsetBottom();}
        }
        return new int[]{CityDialogMetrics.extent(width,left,right,dp(host,10),dp(host,480)),
            CityDialogMetrics.extent(height,top,bottom,dp(host,16),dp(host,680))};
    }
    private TextView mode(String text,Runnable change){TextView t=label(host,text,14,INK,true);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(host,44));t.setFocusable(true);t.setOnClickListener(v->change.run());return t;}
    private void paintModes(){for(TextView v:new TextView[]{citiesMode,placesMode}){boolean selected=v==(allPlaces?placesMode:citiesMode);v.setSelected(selected);v.setTextColor(ThemeStore.foreground(host,selected?ACCENT:INK));if(selected)DashboardSurface.badge(v,14,true);else DashboardSurface.card(v,14,true);}}
    private void switchMode(boolean value){if(value==allPlaces)return;allPlaces=value;showSource=false;epoch.advance();if(pending!=null)ui.removeCallbacks(pending);paintModes();if(value)load();else renderKato();}
    private View choiceRow(String icon,String title,String detail,Runnable action){
        LinearLayout r=new LinearLayout(host);r.setGravity(Gravity.CENTER_VERTICAL);r.setMinimumHeight(dp(host,48));pad(r,8,6);DashboardSurface.card(r,15,true);
        r.addView(new HomeStyle.Icon(host,icon,ACCENT),new LinearLayout.LayoutParams(dp(host,25),dp(host,25)));
        LinearLayout copy=new LinearLayout(host);copy.setOrientation(LinearLayout.VERTICAL);pad(copy,8,0);
        add(copy,label(host,title,14,INK,true),0);if(!detail.isEmpty())add(copy,label(host,detail,12,MUTED,false),2);
        r.addView(copy,new LinearLayout.LayoutParams(0,-2,1));r.addView(new HomeStyle.Icon(host,"chevron",MUTED),new LinearLayout.LayoutParams(dp(host,16),dp(host,16)));
        r.setContentDescription(title+(detail.isEmpty()?"":". "+detail));r.setFocusable(true);r.setOnClickListener(v->action.run());return r;
    }
    private void renderKato(){
        results.removeAllViews();if(kato==null){state.setText("Список городов недоступен · можно ввести вручную");return;}
        List<KatoCityIndex.City> matches=kato.search(input.getText().toString());updateSource(matches.size());
        for(KatoCityIndex.City c:matches){String detail=c.kk.equals(c.ru)?c.regionRu:c.kk+(c.regionRu.isEmpty()?"":" · "+c.regionRu);
            add(results,choiceRow("pin",c.ru,detail,()->choose(new Selection(c.ru,c.referenceRegion(),0,c.kato))),5);
        }
        if(matches.isEmpty())add(results,label(host,"Нет совпадений в списке городов. Можно искать все места или ввести название.",13,MUTED,false),6);
    }
    private void updateSource(int count){
        state.setText(count+" из 90 городов · "+KatoCityIndex.SOURCE+" · ⓘ"+(showSource?"\nhttps://stat.gov.kz/ru/classifiers/statistical/21/\nhttps://stat.gov.kz/ru/description/":""));
    }
    private void choose(Selection value){if(consumed||!isShowing())return;consumed=true;dialog.dismiss();if(!host.isFinishing()&&!host.isDestroyed())accept.accept(value);}
    private void selectVerified(Selection value,CatalogReadSelection.Selected shown,int ticket){
        if(!epoch.isCurrent(ticket)||!dialog.isShowing())return;
        int chosenTicket=epoch.advance();results.removeAllViews();state.setText("Проверяю выбранное место…");
        IO.execute(()->{if(!epoch.isCurrent(chosenTicket))return;boolean valid=false;
            try{
                CatalogReadSelection.Selected now=bridge.select(CatalogGeoFamily.ID);
                if(!CatalogReaderSource.matches(CatalogReaderSource.key(shown,CatalogGeoFamily.ARCHIVE_SHA),now,CatalogGeoFamily.ARCHIVE_SHA))throw new IOException("source changed");
                CatalogGeoFamily.verifyAttribution(bridge,now);
                try(SQLiteDatabase db=CatalogGeoFamily.open(host,bridge,now);
                    Cursor c=db.rawQuery("SELECT name,alternate_names,region FROM territories WHERE geoname_id=? AND feature_class='P' AND status='reference_only'",new String[]{Long.toString(value.geonameId)})){
                    valid=c.moveToFirst()&&GeoCityScope.sameIdentity(value.name,value.region,c.getString(0),c.getString(1),c.getString(2));
                }
                bridge.requireStillSelected(now,CatalogGeoFamily.ID);
            }catch(Exception e){valid=false;}
            boolean ok=valid;ui.post(()->{if(!epoch.isCurrent(chosenTicket)||!dialog.isShowing()||host.isDestroyed())return;
                if(ok)choose(value);else{state.setText("Источник или место изменились. Повторите поиск либо введите город вручную.");}
            });
        });
    }
    private void load(){
        if(!allPlaces||dialog==null||!dialog.isShowing())return;int ticket=epoch.advance();String query=CatalogSnapshot.query(input.getText().toString());results.removeAllViews();state.setText("Ищу в офлайн-справочнике…");
        IO.execute(()->{if(!epoch.isCurrent(ticket))return;ArrayList<String[]> values=new ArrayList<>();String failure="",source="";CatalogReadSelection.Selected selected=null;
            try{selected=bridge.select(CatalogGeoFamily.ID);if(selected.source==CatalogReadSelection.Source.UNAVAILABLE)throw new IOException("unavailable");
                CatalogGeoFamily.verifyAttribution(bridge,selected);source=CatalogReaderSource.label(selected,"GeoNames · CC BY 4.0");
                if(!epoch.isCurrent(ticket))return;try(SQLiteDatabase db=CatalogGeoFamily.open(host,bridge,selected)){
                String sql="SELECT geoname_id,name,alternate_names,region,feature_code FROM territories WHERE "+CityPickerQuery.WHERE+" ORDER BY "+CityPickerQuery.ORDER+" LIMIT ?";
                try(Cursor c=db.rawQuery(sql,CityPickerQuery.args(query,LIMIT))){while(c.moveToNext()){String name=CityPickerQuery.display(c.getLong(0),c.getString(1),c.getString(2),query);values.add(new String[]{name,c.isNull(3)?"":c.getString(3),c.getString(4),Long.toString(c.getLong(0))});}}
            }bridge.requireStillSelected(selected,CatalogGeoFamily.ID);
            }catch(Exception e){values.clear();source="";failure="Справочник недоступен. Можно ввести город вручную.";}
            String error=failure,sourceLabel=source;CatalogReadSelection.Selected shown=selected;ui.post(()->{if(!epoch.isCurrent(ticket)||!dialog.isShowing()||host.isDestroyed())return;results.removeAllViews();state.setText(error.isEmpty()?(values.isEmpty()?"Нет совпадений. Можно сохранить введённое название.\n"+sourceLabel:"Показано "+values.size()+" · "+sourceLabel):error);
                for(String[] v:values)add(results,choiceRow("pin",v[0],v[1],()->selectVerified(new Selection(v[0],v[1],Long.parseLong(v[3])),shown,ticket)),5);
            });
        });
    }
}
