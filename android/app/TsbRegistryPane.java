package org.microcore.genesis.lab;

import android.app.Activity;
import android.os.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;

import java.util.*;
import java.util.concurrent.*;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Local-only factual TSB index. Not repair instructions or VIN applicability. */
final class TsbRegistryPane {
    private static final int PAGE=40;
    private static final String ID="nhtsa-tsb-packed",ARCHIVE_SHA="aa0e164d89cbdc9b07c5f89acf76f018d3b553bc3a5e83ab83286d60b9514c1f";
    private static final long ARCHIVE_SIZE=49016832;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Activity host;private final CatalogReaderBridge bridge;private final Runnable exit;private final Handler ui=new Handler(Looper.getMainLooper());
    private final RegistryQueryEpoch epoch=new RegistryQueryEpoch();
    private String query="",vehicleBinding="";private int page,total;private long vehicleId;private boolean closed;private Runnable pending;
    private LinearLayout rows;private TextView state,prev,next,provenance;private EditText input;
    TsbRegistryPane(Activity a,Bundle b,Runnable exit){host=a;bridge=new CatalogReaderBridge(a);this.exit=exit;if(b!=null){query=CatalogSnapshot.query(b.getString("query"));vehicleId=Math.max(0L,b.getLong("vehicle",0));vehicleBinding=b.getString("vehicleBinding","");page=Math.max(0,Math.min(10000,b.getInt("page")));}}
    Bundle save(){Bundle b=new Bundle();b.putString("query",query);b.putLong("vehicle",vehicleId);b.putString("vehicleBinding",vehicleBinding);b.putInt("page",page);return b;}
    boolean back(){if(vehicleId==0)return false;vehicleId=0;vehicleBinding="";page=0;load();return true;}
    void close(){closed=true;epoch.advance();if(pending!=null)ui.removeCallbacks(pending);}
    View create(){
        LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,8);root.setBackgroundColor(ThemeStore.background(root.getContext(),BACK));root.setFocusableInTouchMode(true);
        add(root,sectionHeader(host,"Техбюллетени","NHTSA · реестр документов",()->{if(!back())exit.run();}),0);
        add(root,label(host,"Реестр документов и связей NHTSA, США; не OEM, не инструкции и не гарантия совместимости по VIN.",12,MUTED,false),5);
        input=new EditText(host);input.setHint("Марка, модель, год (например Toyota Camry 2015)");input.setText(query);input.setTextSize(14);input.setSingleLine(true);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});pad(input,12,8);input.setMinHeight(dp(host,48));surface(input,PAPER,20,BORDER,false);add(root,input,5);
        provenance=label(host,"Источник проверяется…",13,MUTED,true);add(root,provenance,4);
        state=label(host,"Открываю реестр…",13,MUTED,false);add(root,state,6);
        ScrollView scroll=new ScrollView(host);rows=new LinearLayout(host);rows.setOrientation(LinearLayout.VERTICAL);scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=new LinearLayout(host);prev=button("‹ Назад",()->{if(page>0){page--;load();}});next=button("Далее ›",()->{if((page+1)*PAGE<total){page++;load();}});bar.addView(prev,new LinearLayout.LayoutParams(0,-2,1));bar.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(root,bar,4);
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){query=CatalogSnapshot.query(s.toString());vehicleId=0;vehicleBinding="";page=0;epoch.advance();if(pending!=null)ui.removeCallbacks(pending);pending=()->load();ui.postDelayed(pending,300);}public void afterTextChanged(Editable e){}});
        root.requestFocus();load();return root;
    }
    private TextView button(String caption,Runnable action){TextView t=label(host,caption,14,ACCENT,true);pad(t,10,10);t.setMinHeight(dp(host,48));t.setGravity(Gravity.CENTER);surface(t,TINT,14,0,true);t.setOnClickListener(v->action.run());return t;}
    private SQLiteDatabase open(CatalogReadSelection.Selected selected)throws Exception{
        if(selected.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE)return SQLiteDatabase.openDatabase(CatalogSealedArchive.open(host,ID,ARCHIVE_SIZE,ARCHIVE_SHA).getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY);
        return bridge.openSignedDatabase(selected,ID);
    }
    private static String text(Cursor c,int col){return c.isNull(col)?"":c.getString(col);}
    private void load(){
        if(closed)return;int ticket=epoch.advance(),requested=page;long selected=vehicleId;String q=query,requestedBinding=vehicleBinding;state.setText("Читаю реестр…");provenance.setText("Источник проверяется…");rows.removeAllViews();prev.setEnabled(false);next.setEnabled(false);
        IO.execute(()->{if(!epoch.isCurrent(ticket))return;ArrayList<String[]> found=new ArrayList<>();int count=0;String failure="",vehicle="",source="",binding="";
            try{CatalogReadSelection.Selected chosen=bridge.select(ID);
                if(chosen.source==CatalogReadSelection.Source.UNAVAILABLE)throw new IOException("catalog unavailable");
                binding=CatalogReaderSource.key(chosen,ARCHIVE_SHA);
                if(selected>0&&!CatalogReaderSource.matches(requestedBinding,chosen,ARCHIVE_SHA))throw new IOException("snapshot changed");
                source=CatalogReaderSource.label(chosen,"NHTSA");
                if(!epoch.isCurrent(ticket))return;
                try(SQLiteDatabase db=open(chosen)){
                    try(Cursor c=db.rawQuery("SELECT (SELECT count(*) FROM bulletins),(SELECT sum(association_count) FROM packed_links)",null)){
                        if(!c.moveToFirst()||c.isNull(1)||c.getLong(0)<=0||c.getLong(1)<=0)throw new IOException("index coverage");
                        source+=" · "+c.getLong(0)+" документов · "+c.getLong(1)+" связей";
                    }
                    if(selected==0){
                        String where="v.search_text LIKE ? ESCAPE '\\'";String[] params={NationalRegistryQuery.like(q)};
                        try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM vehicles v WHERE "+where,params)){if(c.moveToFirst())count=c.getInt(0);}
                        // A vehicle with a missing pack is unavailable, not a false zero.
                        try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM vehicles v JOIN packed_links p ON p.vehicle_id=v.id WHERE "+where,params)){if(!c.moveToFirst()||c.getLong(0)!=count)throw new IOException("missing or duplicate pack");}
                        int offset=NationalRegistryQuery.page(requested,count)*PAGE;
                        try(Cursor c=db.rawQuery("SELECT v.id,v.make,v.model,v.model_year,p.bulletin_count,p.association_count FROM vehicles v JOIN packed_links p ON p.vehicle_id=v.id WHERE "+where+" ORDER BY v.make,v.model,v.model_year,v.id LIMIT ? OFFSET ?",new String[]{params[0],Integer.toString(PAGE),Integer.toString(offset)})){
                            while(c.moveToNext())found.add(new String[]{text(c,0),text(c,1)+" "+text(c,2)+" "+text(c,3),text(c,4)+" бюллетеней · "+text(c,5)+" связей",""});
                        }
                    }else{
                        List<TsbPackedLinks.Entry> links=Collections.emptyList();
                        try(Cursor c=db.rawQuery("SELECT v.make,v.model,v.model_year,p.association_count,p.bulletin_count,p.payload FROM vehicles v JOIN packed_links p ON p.vehicle_id=v.id WHERE v.id=?",new String[]{Long.toString(selected)})){
                            if(!c.moveToFirst())throw new IOException("linked source missing");vehicle=text(c,0)+" "+text(c,1)+" "+text(c,2);links=TsbPackedLinks.decode(c.getBlob(5),c.getInt(3),c.getInt(4));count=links.size();
                        }
                        if(!epoch.isCurrent(ticket))return;
                        int from=NationalRegistryQuery.page(requested,count)*PAGE,to=Math.min(count,from+PAGE);
                        HashMap<Integer,String> components=new HashMap<>();
                        try(Cursor c=db.rawQuery("SELECT id,name FROM components",null)){while(c.moveToNext())components.put(c.getInt(0),text(c,1));}
                        for(int i=from;i<to;i++){
                            TsbPackedLinks.Entry entry=links.get(i);if(!epoch.isCurrent(ticket))return;
                            try(Cursor c=db.rawQuery("SELECT nhtsa_id,document_id,communication_date,communication_type FROM bulletins WHERE id=?",new String[]{Integer.toString(entry.bulletin)})){
                                if(!c.moveToFirst())throw new IOException("missing bulletin");
                                List<String> names=new ArrayList<>();for(int id:entry.components){String name=components.get(id);if(name==null)throw new IOException("component missing");if(!name.isEmpty())names.add(name);}
                                found.add(new String[]{text(c,0),text(c,1).isEmpty()?"NHTSA "+text(c,0):text(c,1),text(c,2)+" · "+text(c,3),String.join(" · ",names)});
                            }
                        }
                    }
                }bridge.requireStillSelected(chosen,ID);
            }catch(Exception ex){found.clear();count=0;source="Источник недоступен";binding="";failure="snapshot changed".equals(ex.getMessage())?"Снимок изменился. Вернитесь к автомобилям и выберите модель заново.":"storage".equals(ex.getMessage())?"Недостаточно места для локальной копии.":"Реестр недоступен, изменился или не прошёл проверку. Результат неизвестен.";}
            int n=count;String error=failure,name=vehicle,verifiedSource=source,verifiedBinding=binding;
            ui.post(()->{if(closed||!epoch.isCurrent(ticket)||host.isDestroyed())return;total=n;page=NationalRegistryQuery.page(requested,n);rows.removeAllViews();provenance.setText(verifiedSource);state.setText(error.isEmpty()?(selected==0?"Автомобили: ":name+" · бюллетени: ")+n+" · "+(page+1)+"/"+Math.max(1,(n+PAGE-1)/PAGE):error);
                if(selected!=0)add(rows,button("‹ К автомобилям",()->back()),5);
                for(String[] x:found){LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.VERTICAL);pad(row,12,9);surface(row,PAPER,15,BORDER,false);TextView title=label(host,x[1],15,INK,true);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);add(row,title,0);add(row,label(host,x[2],12,MUTED,false),3);
                    if(selected==0)row.setOnClickListener(v->{try{long id=Long.parseLong(x[0]);if(id<=0||verifiedBinding.isEmpty())throw new NumberFormatException();vehicleId=id;vehicleBinding=verifiedBinding;page=0;load();}catch(NumberFormatException invalid){state.setText("Идентификатор автомобиля недоступен.");}});
                    else row.setOnClickListener(v->{row.setOnClickListener(null);title.setMaxLines(Integer.MAX_VALUE);add(row,label(host,"NHTSA ID "+x[0]+"\n"+x[3]+"\nИсточник: NHTSA, проверенный снимок. Применимость к VIN не подтверждена.",12,MUTED,false),5);});
                    add(rows,row,6);}
                if(found.isEmpty()&&error.isEmpty())add(rows,label(host,"Нет совпадений.",14,MUTED,false),10);
                prev.setEnabled(error.isEmpty()&&page>0);next.setEnabled(error.isEmpty()&&(page+1)*PAGE<total);
            });
        });
    }
}
