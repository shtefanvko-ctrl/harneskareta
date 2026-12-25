package org.microcore.genesis.lab;

import android.app.Activity;
import android.app.AlertDialog;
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
        final String name,region;final long geonameId;
        Selection(String name,String region,long geonameId){this.name=name;this.region=region;this.geonameId=geonameId;}
    }
    private final Activity host;private final Consumer<Selection> accept;
    private final Handler ui=new Handler(Looper.getMainLooper());private final RegistryQueryEpoch epoch=new RegistryQueryEpoch();
    private AlertDialog dialog;private EditText input;private LinearLayout results;private TextView state;private Runnable pending;private final CatalogReaderBridge bridge;
    CityPicker(Activity host,Consumer<Selection> accept){this.host=host;this.accept=accept;bridge=new CatalogReaderBridge(host);}
    void show(String initial){
        LinearLayout content=new LinearLayout(host);content.setOrientation(LinearLayout.VERTICAL);pad(content,14,6);
        input=new EditText(host);input.setSingleLine(true);input.setTextSize(15);input.setHint("Город, район, населённый пункт");input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});input.setText(initial);add(content,input,3);
        state=label(host,"GeoNames · CC BY 4.0 · проверка справочника",12,MUTED,false);add(content,state,3);
        ScrollView scroll=new ScrollView(host);results=new LinearLayout(host);results.setOrientation(LinearLayout.VERTICAL);scroll.addView(results);content.addView(scroll,new LinearLayout.LayoutParams(-1,dp(host,240)));
        dialog=new AlertDialog.Builder(host).setTitle("Выбрать населённое место").setView(content).setPositiveButton("Сохранить введённое",null).setNegativeButton("Отмена",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String clean=CatalogSnapshot.query(input.getText().toString());if(clean.isEmpty()){input.setError("Укажите название");return;}choose(new Selection(clean,"",0));}));
        dialog.setOnDismissListener(d->{epoch.advance();if(pending!=null)ui.removeCallbacks(pending);});
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){epoch.advance();results.removeAllViews();state.setText("Ищу в справочнике…");if(pending!=null)ui.removeCallbacks(pending);pending=()->load();ui.postDelayed(pending,250);}public void afterTextChanged(Editable e){}});
        dialog.show();load();
    }
    private void choose(Selection value){accept.accept(value);dialog.dismiss();}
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
        if(dialog==null||!dialog.isShowing())return;int ticket=epoch.advance();String query=CatalogSnapshot.query(input.getText().toString());results.removeAllViews();state.setText("Ищу в офлайн-справочнике…");
        IO.execute(()->{if(!epoch.isCurrent(ticket))return;ArrayList<String[]> values=new ArrayList<>();String failure="",source="";CatalogReadSelection.Selected selected=null;
            try{selected=bridge.select(CatalogGeoFamily.ID);if(selected.source==CatalogReadSelection.Source.UNAVAILABLE)throw new IOException("unavailable");
                CatalogGeoFamily.verifyAttribution(bridge,selected);source=CatalogReaderSource.label(selected,"GeoNames · CC BY 4.0");
                if(!epoch.isCurrent(ticket))return;try(SQLiteDatabase db=CatalogGeoFamily.open(host,bridge,selected)){
                String sql="SELECT geoname_id,name,alternate_names,region,feature_code FROM territories WHERE "+CityPickerQuery.WHERE+" ORDER BY "+CityPickerQuery.ORDER+" LIMIT ?";
                try(Cursor c=db.rawQuery(sql,CityPickerQuery.args(query,LIMIT))){while(c.moveToNext()){String name=CityPickerQuery.display(c.getLong(0),c.getString(1),c.getString(2),query);values.add(new String[]{name,c.isNull(3)?"":c.getString(3),c.getString(4),Long.toString(c.getLong(0))});}}
            }bridge.requireStillSelected(selected,CatalogGeoFamily.ID);
            }catch(Exception e){values.clear();source="";failure="Справочник недоступен. Можно ввести город вручную.";}
            String error=failure,sourceLabel=source;CatalogReadSelection.Selected shown=selected;ui.post(()->{if(!epoch.isCurrent(ticket)||!dialog.isShowing()||host.isDestroyed())return;results.removeAllViews();state.setText(error.isEmpty()?(values.isEmpty()?"Нет совпадений. Можно сохранить введённое название.\n"+sourceLabel:"Показано "+values.size()+" · "+sourceLabel):error);
                for(String[] v:values){TextView item=label(host,v[0]+(v[1].isEmpty()?"":" · "+v[1]),14,INK,true);pad(item,9,8);item.setMinHeight(dp(host,44));item.setMaxLines(2);item.setEllipsize(TextUtils.TruncateAt.END);surface(item,PAPER,12,BORDER,false);item.setFocusable(true);item.setOnClickListener(x->selectVerified(new Selection(v[0],v[1],Long.parseLong(v[3])),shown,ticket));add(results,item,4);}
            });
        });
    }
}
