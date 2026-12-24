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
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import static org.microcore.genesis.lab.HomeStyle.*;

/** National reference layers, separate from real offers and local customer data. */
final class NationalRegistryPane {
    private static final int PAGE=NationalRegistryQuery.PAGE;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Activity host;private final Runnable exit;private final Handler ui=new Handler(Looper.getMainLooper());
    private LinearLayout rows;private TextView state,prev,next,notice;private Spinner filters;
    private final RegistryQueryEpoch generation=new RegistryQueryEpoch();
    private String query="";private int page,total,filter;private boolean geo=true,extra,closed;private Runnable pending;private boolean updating;
    NationalRegistryPane(Activity host,Bundle b,Runnable exit){this.host=host;this.exit=exit;if(b!=null){query=CatalogSnapshot.query(b.getString("query"));geo=b.getBoolean("geo",true);extra=b.getBoolean("extra",false);filter=extra?Math.max(0,Math.min(3,b.getInt("filter"))):NationalRegistryQuery.filter(geo,b.getInt("filter"));page=Math.max(0,b.getInt("page"));}}
    Bundle save(){Bundle b=new Bundle();b.putString("query",query);b.putBoolean("geo",geo);b.putBoolean("extra",extra);b.putInt("filter",filter);b.putInt("page",page);return b;}
    void close(){closed=true;generation.advance();if(pending!=null)ui.removeCallbacks(pending);}
    View create(){
        LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,8);root.setBackgroundColor(BACK);root.setFocusableInTouchMode(true);
        add(root,sectionHeader(host,"Казахстан","Открытые национальные справочники",exit),0);
        LinearLayout types=new LinearLayout(host);types.addView(button("Геоточки",()->switchMode(true,false)),new LinearLayout.LayoutParams(0,-2,1));types.addView(button("Коды",()->switchMode(false,false)),new LinearLayout.LayoutParams(0,-2,1));types.addView(button("Архив",()->switchMode(false,true)),new LinearLayout.LayoutParams(0,-2,1));add(root,types,6);
        notice=label(host,"",12,MUTED,false);add(root,notice,4);
        EditText input=new EditText(host);input.setHint("Название, город, код");input.setText(query);input.setTextSize(14);input.setSingleLine(true);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});pad(input,12,8);input.setMinHeight(dp(host,48));surface(input,PAPER,20,BORDER,false);add(root,input,5);
        filters=new Spinner(host);filters.setMinimumHeight(dp(host,44));add(root,filters,5);setFilters();
        state=label(host,"Открываю реестр…",13,MUTED,false);add(root,state,6);
        ScrollView scroll=new ScrollView(host);rows=new LinearLayout(host);rows.setOrientation(LinearLayout.VERTICAL);scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=new LinearLayout(host);prev=button("‹ Назад",()->{if(page>0){page--;load();}});next=button("Далее ›",()->{if((page+1)*PAGE<total){page++;load();}});bar.addView(prev,new LinearLayout.LayoutParams(0,-2,1));bar.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(root,bar,4);
        filters.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int pos,long id){if(updating||filter==pos)return;filter=pos;page=0;load();}});
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){query=CatalogSnapshot.query(s.toString());page=0;generation.advance();if(pending!=null)ui.removeCallbacks(pending);pending=()->load();ui.postDelayed(pending,250);}public void afterTextChanged(Editable e){}});
        root.requestFocus();load();return root;
    }
    private void switchMode(boolean g,boolean e){if(g==geo&&e==extra)return;geo=g;extra=e;filter=0;page=0;setFilters();load();}
    private void setFilters(){updating=true;String[] values=extra?new String[]{"Все","Обслуживание","Кандидаты услуг","Поколения авто"}:geo?NationalRegistryQuery.GEO_FILTERS:NationalRegistryQuery.CLASS_FILTERS;ArrayAdapter<String> a=new ArrayAdapter<>(host,android.R.layout.simple_spinner_item,values);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);filters.setAdapter(a);filters.setSelection(filter);notice.setText(extra?"Архив обслуживания, кандидаты услуг и исходные поколения. Не подтверждают применимость, цену либо наличие исполнителя.":geo?"© OpenStreetMap contributors · ODbL · снимок 22.12.2026. Геоточки не являются зарегистрированными исполнителями. Территории: GeoNames CC BY 4.0, не КАТО.":"Классификаторы БНС РК и UN CPC. Коды не подтверждают наличие товара, цену или возможность записи.");updating=false;}
    private TextView button(String caption,Runnable action){TextView t=label(host,caption,14,ACCENT,true);pad(t,10,10);t.setMinHeight(dp(host,48));t.setGravity(Gravity.CENTER);surface(t,TINT,14,0,true);t.setOnClickListener(v->action.run());return t;}
    private static String hash(File file)throws Exception{MessageDigest m=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)m.update(buf,0,n);}StringBuilder s=new StringBuilder();for(byte b:m.digest())s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
    private File checkedFile(boolean geo,boolean extra)throws Exception{
        String base=extra?"archive-extras":geo?"national-geo":"national-classifiers",digest;
        try(InputStream in=host.getAssets().open(base+".sha256")){byte[] b=new byte[128];int n=in.read(b);digest=new String(b,0,n,StandardCharsets.UTF_8).trim();}
        if(!digest.matches("[a-f0-9]{64}"))throw new IOException("Reference checksum");
        File file=new File(host.getFilesDir(),base+"-"+digest.substring(0,16)+".sqlite");
        if(!file.isFile()||!digest.equals(hash(file))){
            File temp=File.createTempFile(base,".tmp",host.getFilesDir());
            try{try(InputStream in=host.getAssets().open(base+".sqlite");FileOutputStream out=new FileOutputStream(temp)){byte[] b=new byte[8192];int n;long total=0;while((n=in.read(b))!=-1){total+=n;if(total>40L*1024*1024)throw new IOException("Reference DB size");out.write(b,0,n);}out.getFD().sync();}
                if(!digest.equals(hash(temp))||!temp.renameTo(file))throw new IOException("Reference DB checksum/copy");
            }finally{if(temp.exists())temp.delete();}
        }
        return file;
    }
    private GeoCityScope.Match resolveCity(SQLiteDatabase db,String selected,String selectedRegion,long id){
        String primary="",aliases="",region=selectedRegion;
        if(id>0)try(Cursor c=db.rawQuery("SELECT name,alternate_names,region FROM territories WHERE geoname_id=? AND feature_class='P' AND status='reference_only'",new String[]{Long.toString(id)})){
            if(!c.moveToFirst())return null;primary=c.getString(0);aliases=c.getString(1);region=c.getString(2);
        }
        List<GeoCityScope.Match> pairs=new ArrayList<>();
        try(Cursor c=db.rawQuery("SELECT DISTINCT city,region FROM places WHERE city<>''",null)){
            while(c.moveToNext())pairs.add(new GeoCityScope.Match(c.getString(0),c.getString(1)));
        }
        return GeoCityScope.resolve(selected,region,primary,aliases,pairs);
    }
    private void load(){
        if(closed)return;int request=generation.advance(),requestedPage=page,f=filter;String q=query;boolean g=geo,e=extra,territory=NationalRegistryQuery.territories(geo,filter);state.setText("Читаю данные…");prev.setEnabled(false);next.setEnabled(false);
        android.content.SharedPreferences prefs=host.getPreferences(Activity.MODE_PRIVATE);String selectedCity=prefs.getString("city_choice",""),selectedRegion=prefs.getString("city_region","");long selectedId=prefs.getLong("city_geoname_id",0);
        boolean scoped=!e&&NationalRegistryQuery.localCity(g,f);
        IO.execute(()->{
            if(!generation.isCurrent(request))return;
            ArrayList<String[]> found=new ArrayList<>();int count=0;String failure="",scopeLabel="";
            try{File file=checkedFile(g,e);if(!generation.isCurrent(request))return;try(SQLiteDatabase db=SQLiteDatabase.openDatabase(file.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY)){
                GeoCityScope.Match city=scoped?resolveCity(db,selectedCity,selectedRegion,selectedId):null;
                if(scoped)scopeLabel=city==null?(selectedCity.isEmpty()?"Выберите город в шапке приложения.":"Нет однозначного совпадения города в карте: "+selectedCity):city.name+(city.region.isEmpty()?"":" · "+city.region);
                String table=territory?"territories":g?"places":"codes",where=e?NationalRegistryQuery.whereExtra(f):NationalRegistryQuery.where(g,f,city);String[] args=e?NationalRegistryQuery.argsExtra(f,q):NationalRegistryQuery.args(g,f,q,city);
                try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM "+table+" WHERE "+where,args)){if(c.moveToFirst())count=c.getInt(0);}
                int offset=NationalRegistryQuery.page(requestedPage,count)*PAGE;
                String[] a=Arrays.copyOf(args,args.length+2);a[args.length]=Integer.toString(PAGE);a[args.length+1]=Integer.toString(offset);
                String select=territory?"name,feature_class,feature_code||CASE WHEN status='historical_or_abandoned' THEN ' · историческое/заброшенное' ELSE '' END,region,alternate_names,latitude,longitude,'GeoNames · CC BY 4.0 · https://www.geonames.org/export/'":g?"name,kind,category,CASE WHEN region='' THEN city WHEN city='' THEN 'Регион: '||region ELSE city||' · '||region END,address,latitude,longitude,source_url":"name_ru,name_kz,name_en,source_id,code,version,source_url,is_leaf";
                String order=territory?"CASE WHEN geoname_id=1520316 THEN 0 ELSE 1 END,name,geoname_id":g?"CASE WHEN city='Усть-Каменогорск' THEN 0 ELSE 1 END,name,osm_key":"source_id,code";
                try(Cursor c=db.rawQuery("SELECT "+select+" FROM "+table+" WHERE "+where+" ORDER BY "+order+" LIMIT ? OFFSET ?",a)){while(c.moveToNext()){String[] row=new String[8];for(int i=0;i<8;i++)row[i]=c.isNull(i)?"":c.getString(i);found.add(row);}}
            }}catch(Exception failureCause){failure="Справочник не установлен или не прошёл проверку.";}
            int n=count;String error=failure,scope=scopeLabel;
            ui.post(()->{if(closed||!generation.isCurrent(request)||host.isDestroyed())return;total=n;page=NationalRegistryQuery.page(requestedPage,n);rows.removeAllViews();state.setText(error.isEmpty()?(scoped?scope+"\n":"")+n+" записей · страница "+(page+1)+" / "+Math.max(1,(n+PAGE-1)/PAGE):error);
                for(String[] x:found){LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.VERTICAL);pad(row,12,9);surface(row,PAPER,15,BORDER,false);String title=g?x[0]:!x[0].isEmpty()?x[0]:!x[1].isEmpty()?x[1]:x[2];TextView t=label(host,title,15,INK,true);t.setMaxLines(2);t.setEllipsize(android.text.TextUtils.TruncateAt.END);add(row,t,0);String meta=territory?(x[1].equals("P")?"Населённое место":"Территория")+" · "+x[2]+" · "+(x[3].isEmpty()?"Регион не указан":x[3]):g?(x[1].equals("store")?"Магазин":x[1].equals("facility")?"Общественный объект":"Точка услуг")+" · "+x[2]+" · "+(x[3].isEmpty()?"Город не указан":x[3]):x[3]+" · "+x[4]+" · "+x[5];add(row,label(host,meta,12,MUTED,false),3);row.setOnClickListener(v->{row.setOnClickListener(null);t.setMaxLines(Integer.MAX_VALUE);if(g){add(row,label(host,x[4]+"\n"+x[5]+", "+x[6]+"\n"+x[7],12,MUTED,false),5);}else{add(row,label(host,x[1]+"\n"+x[2]+"\n"+x[6],12,MUTED,false),5);}});add(rows,row,6);}
                if(found.isEmpty()&&error.isEmpty())add(rows,label(host,"Нет совпадений.",14,MUTED,false),10);
                prev.setEnabled(page>0);next.setEnabled((page+1)*PAGE<total);
            });
        });
    }
}
