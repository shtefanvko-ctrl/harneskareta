package org.microcore.genesis.lab;
import android.app.Activity;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Source registry, not vehicle fitment. Bounded paginated read-only queries on a separate verified database. */
final class RawVehiclePane {
    private static final int PAGE=RawVehicleQuery.PAGE;
    private static final String ID="vpic-raw", SEALED_SHA="f6154c550043cc98f6f2b2cc854ae1b3d16f87eafb56f159fdc0efcb6d44949f";
    private static final long SEALED_SIZE=2965504;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Activity host;private final CatalogReaderBridge bridge;private final Runnable exit;private final Handler ui=new Handler(Looper.getMainLooper());
    private LinearLayout rows;private TextView state,prev,next,provenance;
    private final RegistryQueryEpoch generation=new RegistryQueryEpoch();
    private String query="";private int page,total;
    private boolean closed;
    private Runnable pending;
    RawVehiclePane(Activity host,Bundle b,Runnable exit){this.host=host;bridge=new CatalogReaderBridge(host);this.exit=exit;if(b!=null){query=CatalogSnapshot.query(b.getString("query"));page=Math.max(0,Math.min(1000,b.getInt("page")));}}
    Bundle save(){Bundle b=new Bundle();b.putString("query",query);b.putInt("page",page);return b;}
    void close(){closed=true;generation.advance();if(pending!=null)ui.removeCallbacks(pending);}
    View create(){
        LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,8);root.setBackgroundColor(ThemeStore.background(root.getContext(),BACK));root.setFocusableInTouchMode(true);
        add(root,sectionHeader(host,"Сырой реестр","NHTSA vPIC · все типы транспорта",exit),0);
        add(root,label(host,"Исходные записи моделей. Тип, поколение, двигатель и совместимость конкретной записи не подтверждены.",13,MUTED,false),7);
        EditText input=new EditText(host);input.setHint("Марка, модель или ID");input.setText(query);input.setTextSize(14);input.setSingleLine(true);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});pad(input,12,8);input.setMinHeight(dp(host,48));surface(input,PAPER,20,BORDER,false);add(root,input,7);
        provenance=label(host,"Источник проверяется…",13,MUTED,true);add(root,provenance,4);
        state=label(host,"Открываю реестр…",13,MUTED,false);add(root,state,6);
        ScrollView scroll=new ScrollView(host);rows=new LinearLayout(host);rows.setOrientation(LinearLayout.VERTICAL);scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=new LinearLayout(host);bar.setGravity(Gravity.CENTER_VERTICAL);
        prev=button("‹ Назад",()->{if(page>0){page--;load();}});next=button("Далее ›",()->{if((page+1)*PAGE<total){page++;load();}});bar.addView(prev,new LinearLayout.LayoutParams(0,-2,1));bar.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(root,bar,5);
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){query=CatalogSnapshot.query(s.toString());page=0;generation.advance();if(pending!=null)ui.removeCallbacks(pending);pending=()->load();ui.postDelayed(pending,250);}public void afterTextChanged(Editable e){}});
        root.requestFocus();load();return root;
    }
    private TextView button(String caption,Runnable action){TextView t=label(host,caption,14,ACCENT,true);pad(t,10,10);t.setMinHeight(dp(host,48));t.setGravity(Gravity.CENTER);surface(t,TINT,14,0,true);t.setOnClickListener(v->action.run());return t;}
    private File checkedArchive()throws Exception{return CatalogSealedArchive.open(host,ID,SEALED_SIZE,SEALED_SHA);}
    private SQLiteDatabase open(CatalogReadSelection.Selected selected)throws Exception{
        if(selected.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE)return SQLiteDatabase.openDatabase(checkedArchive().getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY);
        return bridge.openSignedDatabase(selected,ID);
    }
    private void load(){
        if(closed)return;int request=generation.advance(),requestedPage=page;String q=query;state.setText("Читаю реестр…");provenance.setText("Источник проверяется…");rows.removeAllViews();prev.setEnabled(false);next.setEnabled(false);
        IO.execute(()->{
            if(!generation.isCurrent(request))return;
            ArrayList<String[]> found=new ArrayList<>();int count=0;String failure="",source="";
            try{CatalogReadSelection.Selected selected=bridge.select(ID);
                if(selected.source==CatalogReadSelection.Source.UNAVAILABLE)throw new IOException("catalog unavailable");
                source=selected.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE?"Встроенный архив · NHTSA vPIC":
                  (selected.source==CatalogReadSelection.Source.SIGNED_PREVIOUS?"Предыдущий проверенный снимок · ":"Подписанный снимок · ")+selected.generation+" · "+selected.manifestDigest.substring(0,12);
                if(!generation.isCurrent(request))return;try(SQLiteDatabase db=open(selected)){
                String where=RawVehicleQuery.WHERE;
                String[] args=RawVehicleQuery.args(q);
                try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM vehicle_model_raw WHERE "+where,args)){if(c.moveToFirst())count=c.getInt(0);}
                int offset=RawVehicleQuery.page(requestedPage,count)*PAGE;
                String[] a=Arrays.copyOf(args,6);a[4]=Integer.toString(PAGE);a[5]=Integer.toString(offset);
                try(Cursor c=db.rawQuery("SELECT make_name,model_name,make_id,model_id FROM vehicle_model_raw WHERE "+where+" ORDER BY make_name COLLATE NOCASE,model_name COLLATE NOCASE,model_id LIMIT ? OFFSET ?",a)){while(c.moveToNext())found.add(new String[]{c.getString(0),c.getString(1),c.getString(2),c.getString(3)});}
            }bridge.requireStillSelected(selected,ID);
            }catch(Exception e){found.clear();count=0;source="Источник недоступен";failure="storage".equals(e.getMessage())?"Недостаточно места для локальной копии.":"Исходный реестр не установлен, изменился или не прошёл проверку. Результат неизвестен.";}
            int n=count;String error=failure,verifiedSource=source;
            ui.post(()->{if(closed||!generation.isCurrent(request)||host.isDestroyed())return;total=n;page=RawVehicleQuery.page(requestedPage,n);rows.removeAllViews();provenance.setText(verifiedSource);state.setText(error.isEmpty()?n+" записей · страница "+(page+1)+" / "+Math.max(1,(n+PAGE-1)/PAGE):error);
                for(String[] x:found){LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.VERTICAL);pad(row,12,9);surface(row,PAPER,15,BORDER,false);add(row,label(host,x[0]+" "+x[1],16,INK,true),0);add(row,label(host,"Make ID "+x[2]+" · Model ID "+x[3],12,MUTED,false),3);add(rows,row,6);}
                if(found.isEmpty()&&error.isEmpty())add(rows,label(host,"Нет совпадений.",14,MUTED,false),10);
                prev.setEnabled(error.isEmpty()&&page>0);next.setEnabled(error.isEmpty()&&(page+1)*PAGE<total);
            });
        });
    }
}
