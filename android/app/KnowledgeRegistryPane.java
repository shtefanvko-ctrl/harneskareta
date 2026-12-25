package org.microcore.genesis.lab;
import android.app.Activity;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.io.*;

import java.util.*;
import java.util.concurrent.*;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Separate licensed knowledge snapshots; not actual KARETA orders or providers. */
final class KnowledgeRegistryPane {
    private static final int PAGE=40;
    private static final String REPAIR="open-repair-mobile",ONET="onet-mobile",REPAIR_SHA="4b83943682b6a63df895ec67d848506e195c53413aef4663641d2009fd4b9009",ONET_SHA="828bc5feca1778d20975629916cf6651c8fd7241f2df9097f4443e33465351eb";
    private static final long REPAIR_SIZE=46592000,ONET_SIZE=11636736;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Activity host;private final CatalogReaderBridge bridge;private final Runnable exit;private final Handler ui=new Handler(Looper.getMainLooper());
    private LinearLayout rows;private TextView state,prev,next,notice,provenance;private Spinner filter;
    private final RegistryQueryEpoch generation=new RegistryQueryEpoch();
    private String query="";private int page,total,selected;private boolean repair=true,closed,updating;private Runnable pending;
    KnowledgeRegistryPane(Activity host,Bundle b,Runnable exit){this.host=host;bridge=new CatalogReaderBridge(host);this.exit=exit;if(b!=null){query=CatalogSnapshot.query(b.getString("query"));repair=b.getBoolean("repair",true);selected=Math.max(0,Math.min(repair?2:3,b.getInt("filter")));page=Math.max(0,b.getInt("page"));}}
    Bundle save(){Bundle b=new Bundle();b.putString("query",query);b.putBoolean("repair",repair);b.putInt("filter",selected);b.putInt("page",page);return b;}
    void close(){closed=true;generation.advance();if(pending!=null)ui.removeCallbacks(pending);}
    View create(){
        LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,8);root.setBackgroundColor(ThemeStore.background(root.getContext(),BACK));root.setFocusableInTouchMode(true);
        add(root,sectionHeader(host,"База знаний","Ремонт и профессии",exit),0);
        LinearLayout tabs=new LinearLayout(host);tabs.addView(button("Ремонты",()->switchMode(true)),new LinearLayout.LayoutParams(0,-2,1));tabs.addView(button("Профессии",()->switchMode(false)),new LinearLayout.LayoutParams(0,-2,1));add(root,tabs,5);
        notice=label(host,"",12,MUTED,false);add(root,notice,5);
        EditText input=new EditText(host);input.setHint("Категория, бренд, страна, профессия");input.setText(query);input.setTextSize(14);input.setSingleLine(true);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});pad(input,12,8);input.setMinHeight(dp(host,48));surface(input,PAPER,20,BORDER,false);add(root,input,5);
        filter=new Spinner(host);filter.setMinimumHeight(dp(host,44));add(root,filter,5);setFilters();
        provenance=label(host,"Источник проверяется…",13,MUTED,true);add(root,provenance,4);
        state=label(host,"Открываю данные…",13,MUTED,false);add(root,state,6);
        ScrollView scroll=new ScrollView(host);rows=new LinearLayout(host);rows.setOrientation(LinearLayout.VERTICAL);scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=new LinearLayout(host);prev=button("‹ Назад",()->{if(page>0){page--;load();}});next=button("Далее ›",()->{if((page+1)*PAGE<total){page++;load();}});bar.addView(prev,new LinearLayout.LayoutParams(0,-2,1));bar.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(root,bar,4);
        filter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int pos,long id){if(updating||selected==pos)return;selected=pos;page=0;load();}});
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){query=CatalogSnapshot.query(s.toString());page=0;generation.advance();if(pending!=null)ui.removeCallbacks(pending);pending=()->load();ui.postDelayed(pending,350);}public void afterTextChanged(Editable e){}});
        root.requestFocus();load();return root;
    }
    private void switchMode(boolean r){if(r==repair)return;repair=r;selected=0;page=0;setFilters();load();}
    private void setFilters(){updating=true;String[] values=repair?new String[]{"Все попытки","Электрические и электронные изделия","Другие изделия"}:new String[]{"Все записи","Профессии","Варианты названий","Рабочие задачи"};ArrayAdapter<String> a=new ArrayAdapter<>(host,android.R.layout.simple_spinner_item,values);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);filter.setAdapter(a);filter.setSelection(selected);notice.setText(repair?"Open Repair Alliance, CC BY-SA 4.0. Мировой опыт групп ремонта; не заказы Кареты, не диагноз и не местные мастера.":"O*NET, U.S. Department of Labor, Employment and Training Administration, CC BY 4.0. Американская классификация профессий и обязанностей; не каталог подтверждённых услуг РК.");updating=false;}
    private TextView button(String caption,Runnable action){TextView t=label(host,caption,14,ACCENT,true);pad(t,10,10);t.setMinHeight(dp(host,48));t.setGravity(Gravity.CENTER);surface(t,TINT,14,0,true);t.setOnClickListener(v->action.run());return t;}
    private SQLiteDatabase open(CatalogReadSelection.Selected chosen,boolean repair)throws Exception{
        String id=repair?REPAIR:ONET;
        if(chosen.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE)return SQLiteDatabase.openDatabase(CatalogSealedArchive.open(host,id,repair?REPAIR_SIZE:ONET_SIZE,repair?REPAIR_SHA:ONET_SHA).getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY);
        return bridge.openSignedDatabase(chosen,id);
    }
    private static String join(String[] r,int... idx){StringBuilder b=new StringBuilder();for(int i:idx)if(!r[i].isEmpty()){if(b.length()>0)b.append(" · ");b.append(r[i]);}return b.toString();}
    private void load(){
        if(closed)return;int ticket=generation.advance(),requested=page,f=selected;String q=query;boolean r=repair;state.setText("Читаю справочник…");provenance.setText("Источник проверяется…");rows.removeAllViews();prev.setEnabled(false);next.setEnabled(false);
        IO.execute(()->{
            if(!generation.isCurrent(ticket))return;
            ArrayList<String[]> found=new ArrayList<>();int count=0;String failure="",source="";
            try{String id=r?REPAIR:ONET;CatalogReadSelection.Selected chosen=bridge.select(id);
                if(chosen.source==CatalogReadSelection.Source.UNAVAILABLE)throw new IOException("catalog unavailable");
                source=CatalogReaderSource.label(chosen,r?"Open Repair Alliance":"O*NET")+(chosen.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE?(r?" · ORDS v0.3":" · 31.1"):"");
                if(!generation.isCurrent(ticket))return;try(SQLiteDatabase db=open(chosen,r)){
                String from,where,select,order;ArrayList<String> args=new ArrayList<>();String like=NationalRegistryQuery.like(q);
                if(r){from="events e LEFT JOIN dimension c ON c.id=e.category LEFT JOIN dimension b ON b.id=e.brand LEFT JOIN dimension k ON k.id=e.country LEFT JOIN dimension p ON p.id=e.provider LEFT JOIN dimension s ON s.id=e.status LEFT JOIN dimension t ON t.id=e.barrier";
                    where=q.trim().isEmpty()?"1":"(c.search_text LIKE ? ESCAPE '\\' OR b.search_text LIKE ? ESCAPE '\\' OR k.search_text LIKE ? ESCAPE '\\' OR p.search_text LIKE ? ESCAPE '\\' OR s.search_text LIKE ? ESCAPE '\\')";
                    if(!q.trim().isEmpty())for(int i=0;i<5;i++)args.add(like);
                    if(f>0){where+=" AND e.kind=?";args.add(Integer.toString(f-1));}
                    select="COALESCE(c.value,''),COALESCE(b.value,''),COALESCE(k.value,''),e.event_date,COALESCE(s.value,''),COALESCE(p.value,''),COALESCE(t.value,''),COALESCE(CAST(e.age_years AS TEXT),'')";
                    order="e.row_id DESC";
                }else{from="entries";where="search_text LIKE ? ESCAPE '\\'";args.add(like);if(f>0){where+=" AND kind=?";args.add(new String[]{"","occupation","job_title","task"}[f]);}select="title,code,kind,detail,'','','',''";order="id";}
                try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM "+from+" WHERE "+where,args.toArray(new String[0]))){if(c.moveToFirst())count=c.getInt(0);}
                args.add(Integer.toString(PAGE));args.add(Integer.toString(NationalRegistryQuery.page(requested,count)*PAGE));
                try(Cursor c=db.rawQuery("SELECT "+select+" FROM "+from+" WHERE "+where+" ORDER BY "+order+" LIMIT ? OFFSET ?",args.toArray(new String[0]))){while(c.moveToNext()){String[] row=new String[8];for(int i=0;i<8;i++)row[i]=c.isNull(i)?"":c.getString(i);found.add(row);}}
            }bridge.requireStillSelected(chosen,id);
            }catch(Exception ex){found.clear();count=0;source="Источник недоступен";failure="storage".equals(ex.getMessage())?"Недостаточно места для локальной копии.":"Справочник не установлен, изменился или не прошёл проверку. Результат неизвестен.";}
            int n=count;String error=failure,verifiedSource=source;
            ui.post(()->{if(closed||!generation.isCurrent(ticket)||host.isDestroyed())return;total=n;page=NationalRegistryQuery.page(requested,n);rows.removeAllViews();provenance.setText(verifiedSource);state.setText(error.isEmpty()?n+" записей · страница "+(page+1)+" / "+Math.max(1,(n+PAGE-1)/PAGE):error);
                for(String[] x:found){LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.VERTICAL);pad(row,12,9);surface(row,PAPER,15,BORDER,false);TextView title=label(host,x[0].isEmpty()?"Категория не указана":x[0],15,INK,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);add(row,title,0);
                    add(row,label(host,r?join(x,1,2,3,4):join(x,1,2),12,MUTED,false),3);row.setOnClickListener(v->{row.setOnClickListener(null);title.setMaxLines(Integer.MAX_VALUE);add(row,label(host,r?join(x,5,6,7)+"\nhttps://openrepair.org/open-data/downloads/":x[3]+"\nhttps://www.onetcenter.org/database.html",12,MUTED,false),5);});add(rows,row,6);}
                if(found.isEmpty()&&error.isEmpty())add(rows,label(host,"Нет совпадений.",14,MUTED,false),10);
                prev.setEnabled(error.isEmpty()&&page>0);next.setEnabled(error.isEmpty()&&(page+1)*PAGE<total);
            });
        });
    }
}
