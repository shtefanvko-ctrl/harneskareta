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

/** Manufacturer-supplied numbers from public US recall records, never assumed VIN fitment. */
final class RecallRegistryPane {
    private static final int PAGE=40;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Activity host;private final Runnable exit;private final Handler ui=new Handler(Looper.getMainLooper());
    private LinearLayout rows;private TextView state,prev,next,notice;private EditText input;
    private final RegistryQueryEpoch generation=new RegistryQueryEpoch();
    private String query="";private int page,total,partId;private boolean parts=true,closed,updating;private Runnable pending;private File checked;
    RecallRegistryPane(Activity host,Bundle b,Runnable exit){this.host=host;this.exit=exit;if(b!=null){query=CatalogSnapshot.query(b.getString("query"));parts=b.getBoolean("parts",true);partId=Math.max(0,b.getInt("partId"));page=Math.max(0,b.getInt("page"));}}
    Bundle save(){Bundle b=new Bundle();b.putString("query",query);b.putBoolean("parts",parts);b.putInt("partId",partId);b.putInt("page",page);return b;}
    void close(){closed=true;generation.advance();if(pending!=null)ui.removeCallbacks(pending);}
    View create(){
        LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,8);root.setBackgroundColor(BACK);root.setFocusableInTouchMode(true);
        add(root,sectionHeader(host,"Запчасти NHTSA","Номера производителя и отзывы",exit),0);
        LinearLayout tabs=new LinearLayout(host);tabs.addView(button("Номера деталей",()->switchMode(true)),new LinearLayout.LayoutParams(0,-2,1));tabs.addView(button("Отзывные записи",()->switchMode(false)),new LinearLayout.LayoutParams(0,-2,1));add(root,tabs,5);
        notice=label(host,"",12,MUTED,false);add(root,notice,5);setNotice();
        input=new EditText(host);input.setHint("Номер, марка, модель, кампания");input.setText(query);input.setTextSize(14);input.setSingleLine(true);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});pad(input,12,8);input.setMinHeight(dp(host,48));surface(input,PAPER,20,BORDER,false);add(root,input,5);
        state=label(host,"Открываю справочник…",13,MUTED,false);add(root,state,6);
        ScrollView scroll=new ScrollView(host);rows=new LinearLayout(host);rows.setOrientation(LinearLayout.VERTICAL);scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=new LinearLayout(host);prev=button("‹ Назад",()->{if(page>0){page--;load();}});next=button("Далее ›",()->{if((page+1)*PAGE<total){page++;load();}});bar.addView(prev,new LinearLayout.LayoutParams(0,-2,1));bar.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(root,bar,4);
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){if(updating)return;query=CatalogSnapshot.query(s.toString());page=0;partId=0;generation.advance();setNotice();if(pending!=null)ui.removeCallbacks(pending);pending=()->load();ui.postDelayed(pending,300);}public void afterTextChanged(Editable e){}});
        root.requestFocus();load();return root;
    }
    private void switchMode(boolean p){parts=p;partId=0;page=0;setNotice();load();}
    private void openPart(int id,String code){parts=false;partId=id;query="";page=0;updating=true;input.setText("");updating=false;setNotice();load();}
    private void setNotice(){notice.setText("NHTSA · официальные отзывные записи США. Номер производителя не гарантирует применимость к VIN, наличие или действие отзыва в Казахстане."+(partId>0?" Показаны только связи выбранного номера.":""));}
    private TextView button(String caption,Runnable action){TextView t=label(host,caption,14,ACCENT,true);pad(t,10,10);t.setMinHeight(dp(host,48));t.setGravity(Gravity.CENTER);surface(t,TINT,14,0,true);t.setOnClickListener(v->action.run());return t;}
    private static String hash(File file)throws Exception{MessageDigest m=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)m.update(buf,0,n);}StringBuilder s=new StringBuilder();for(byte b:m.digest())s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
    private File checkedFile()throws Exception{
        if(checked!=null&&checked.isFile())return checked;String base="nhtsa-recall-mobile",digest;
        try(InputStream in=host.getAssets().open(base+".sha256")){byte[] b=new byte[128];int n=in.read(b);digest=new String(b,0,n,StandardCharsets.UTF_8).trim();}
        if(!digest.matches("[a-f0-9]{64}"))throw new IOException("Recall checksum");
        File file=new File(host.getFilesDir(),base+"-"+digest.substring(0,16)+".sqlite");
        if(!file.isFile()||!digest.equals(hash(file))){
            File temp=File.createTempFile(base,".tmp",host.getFilesDir());
            try{try(InputStream in=host.getAssets().open(base+".sqlite");FileOutputStream out=new FileOutputStream(temp)){byte[] b=new byte[8192];int n;long total=0;while((n=in.read(b))!=-1){total+=n;if(total>64L*1024*1024)throw new IOException("Recall DB size");out.write(b,0,n);}out.getFD().sync();}
                if(!digest.equals(hash(temp))||!temp.renameTo(file))throw new IOException("Recall DB checksum/copy");
            }finally{if(temp.exists())temp.delete();}
        }checked=file;return file;
    }
    private static String join(String[] r,int... idx){StringBuilder b=new StringBuilder();for(int i:idx)if(!r[i].isEmpty()){if(b.length()>0)b.append(" · ");b.append(r[i]);}return b.toString();}
    private void load(){
        if(closed)return;int ticket=generation.advance(),requested=page,pid=partId;String q=query;boolean p=parts;state.setText("Читаю данные…");prev.setEnabled(false);next.setEnabled(false);
        IO.execute(()->{
            if(!generation.isCurrent(ticket))return;
            ArrayList<String[]> found=new ArrayList<>();int count=0;String failure="";
            try{File file=checkedFile();if(!generation.isCurrent(ticket))return;try(SQLiteDatabase db=SQLiteDatabase.openDatabase(file.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY)){
                String from,where,select,order;ArrayList<String> args=new ArrayList<>();String like=NationalRegistryQuery.like(q);
                if(p){from="part_codes";where="code LIKE ? ESCAPE '\\' OR display LIKE ? ESCAPE '\\'";String norm=q.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]","");args.add(norm.isEmpty()&&!q.isEmpty()?"__no_code__":"%"+norm+"%");args.add(like);select="CAST(id AS TEXT),display,CAST(record_count AS TEXT),CAST(campaign_count AS TEXT),'','','','','',''";order="code";}
                else{from="records r LEFT JOIN dimension c ON c.id=r.campaign LEFT JOIN dimension m ON m.id=r.make LEFT JOIN dimension o ON o.id=r.model LEFT JOIN dimension t ON t.id=r.component LEFT JOIN dimension f ON f.id=r.manufacturer LEFT JOIN dimension n ON n.id=r.component_name LEFT JOIN dimension z ON z.id=r.raw_number";
                    where=q.trim().isEmpty()?"1":"(c.search_text LIKE ? ESCAPE '\\' OR m.search_text LIKE ? ESCAPE '\\' OR o.search_text LIKE ? ESCAPE '\\' OR t.search_text LIKE ? ESCAPE '\\' OR z.search_text LIKE ? ESCAPE '\\' OR r.year LIKE ? ESCAPE '\\')";
                    if(!q.trim().isEmpty())for(int i=0;i<6;i++)args.add(like);
                    if(pid>0){where+=" AND EXISTS (SELECT 1 FROM links l WHERE l.record_id=r.id AND l.part_id=?)";args.add(Integer.toString(pid));}
                    select="COALESCE(c.value,''),COALESCE(m.value,''),COALESCE(o.value,''),r.year,COALESCE(t.value,''),COALESCE(n.value,''),COALESCE(z.value,''),r.received_date,COALESCE(f.value,''),r.kind";order="r.id DESC";
                }
                try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM "+from+" WHERE "+where,args.toArray(new String[0]))){if(c.moveToFirst())count=c.getInt(0);}
                args.add(Integer.toString(PAGE));args.add(Integer.toString(NationalRegistryQuery.page(requested,count)*PAGE));
                try(Cursor c=db.rawQuery("SELECT "+select+" FROM "+from+" WHERE "+where+" ORDER BY "+order+" LIMIT ? OFFSET ?",args.toArray(new String[0]))){while(c.moveToNext()){String[] row=new String[10];for(int i=0;i<10;i++)row[i]=c.isNull(i)?"":c.getString(i);found.add(row);}}
            }}catch(Exception ex){failure="Справочник не установлен или не прошёл проверку.";}
            int n=count;String error=failure;
            ui.post(()->{if(closed||!generation.isCurrent(ticket)||host.isDestroyed())return;total=n;page=NationalRegistryQuery.page(requested,n);rows.removeAllViews();state.setText(error.isEmpty()?n+" записей · страница "+(page+1)+" / "+Math.max(1,(n+PAGE-1)/PAGE):error);
                for(String[] x:found){LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.VERTICAL);pad(row,12,9);surface(row,PAPER,15,BORDER,false);TextView title=label(host,p?x[1]:join(x,1,2,3),15,INK,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);add(row,title,0);
                    add(row,label(host,p?x[2]+" связей · "+x[3]+" кампаний":join(x,0,4,7),12,MUTED,false),3);row.setOnClickListener(v->{if(p){openPart(Integer.parseInt(x[0]),x[1]);}else{row.setOnClickListener(null);title.setMaxLines(Integer.MAX_VALUE);add(row,label(host,join(x,5,6,8,9)+"\nhttps://www.nhtsa.gov/nhtsa-datasets-and-apis",12,MUTED,false),5);}});add(rows,row,6);}
                if(found.isEmpty()&&error.isEmpty())add(rows,label(host,"Нет совпадений.",14,MUTED,false),10);
                prev.setEnabled(page>0);next.setEnabled((page+1)*PAGE<total);
            });
        });
    }
}
