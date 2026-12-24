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
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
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
    private AlertDialog dialog;private EditText input;private LinearLayout results;private TextView state;private Runnable pending;private File verified;
    CityPicker(Activity host,Consumer<Selection> accept){this.host=host;this.accept=accept;}
    void show(String initial){
        LinearLayout content=new LinearLayout(host);content.setOrientation(LinearLayout.VERTICAL);pad(content,14,6);
        input=new EditText(host);input.setSingleLine(true);input.setTextSize(15);input.setHint("Город, район, населённый пункт");input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});input.setText(initial);add(content,input,3);
        state=label(host,"GeoNames · CC BY 4.0 · офлайн",12,MUTED,false);add(content,state,3);
        ScrollView scroll=new ScrollView(host);results=new LinearLayout(host);results.setOrientation(LinearLayout.VERTICAL);scroll.addView(results);content.addView(scroll,new LinearLayout.LayoutParams(-1,dp(host,240)));
        dialog=new AlertDialog.Builder(host).setTitle("Выбрать населённое место").setView(content).setPositiveButton("Сохранить введённое",null).setNegativeButton("Отмена",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String clean=CatalogSnapshot.query(input.getText().toString());if(clean.isEmpty()){input.setError("Укажите название");return;}choose(new Selection(clean,"",0));}));
        dialog.setOnDismissListener(d->{epoch.advance();if(pending!=null)ui.removeCallbacks(pending);});
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){epoch.advance();if(pending!=null)ui.removeCallbacks(pending);pending=()->load();ui.postDelayed(pending,250);}public void afterTextChanged(Editable e){}});
        dialog.show();load();
    }
    private void choose(Selection value){accept.accept(value);dialog.dismiss();}
    private static String checksum(File f)throws Exception{MessageDigest m=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(f)){byte[] a=new byte[8192];int n;while((n=in.read(a))!=-1)m.update(a,0,n);}StringBuilder s=new StringBuilder();for(byte x:m.digest())s.append(String.format(Locale.ROOT,"%02x",x&255));return s.toString();}
    private File file()throws Exception{
        if(verified!=null&&verified.isFile())return verified;
        String digest;try(InputStream in=host.getAssets().open("national-geo.sha256")){byte[] b=new byte[128];int n=in.read(b);digest=new String(b,0,n,StandardCharsets.UTF_8).trim();}
        if(!digest.matches("[a-f0-9]{64}"))throw new IOException("invalid geo digest");
        File f=new File(host.getFilesDir(),"national-geo-"+digest.substring(0,16)+".sqlite");
        if(!f.isFile()||!digest.equals(checksum(f))){
            File temp=File.createTempFile("national-geo-",".tmp",host.getFilesDir());
            try{try(InputStream in=host.getAssets().open("national-geo.sqlite");FileOutputStream out=new FileOutputStream(temp)){byte[] b=new byte[8192];int n;long bytes=0;while((n=in.read(b))!=-1){bytes+=n;if(bytes>40L*1024*1024)throw new IOException("geo size");out.write(b,0,n);}out.getFD().sync();}
            if(!digest.equals(checksum(temp))||!temp.renameTo(f))throw new IOException("geo copy");}finally{if(temp.exists())temp.delete();}
        }verified=f;return f;
    }
    private void load(){
        if(dialog==null||!dialog.isShowing())return;int ticket=epoch.advance();String query=CatalogSnapshot.query(input.getText().toString());state.setText("Ищу в офлайн-справочнике…");
        IO.execute(()->{if(!epoch.isCurrent(ticket))return;ArrayList<String[]> values=new ArrayList<>();String failure="";
            try{File f=file();if(!epoch.isCurrent(ticket))return;try(SQLiteDatabase db=SQLiteDatabase.openDatabase(f.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY)){
                String sql="SELECT geoname_id,name,alternate_names,region,feature_code FROM territories WHERE "+CityPickerQuery.WHERE+" ORDER BY "+CityPickerQuery.ORDER+" LIMIT ?";
                try(Cursor c=db.rawQuery(sql,CityPickerQuery.args(query,LIMIT))){while(c.moveToNext()){String name=CityPickerQuery.display(c.getLong(0),c.getString(1),c.getString(2),query);values.add(new String[]{name,c.isNull(3)?"":c.getString(3),c.getString(4),Long.toString(c.getLong(0))});}}
            }}catch(Exception e){failure="Справочник недоступен. Можно ввести город вручную.";}
            String error=failure;ui.post(()->{if(!epoch.isCurrent(ticket)||!dialog.isShowing()||host.isDestroyed())return;results.removeAllViews();state.setText(error.isEmpty()?(values.isEmpty()?"Нет совпадений. Можно сохранить введённое название.":"Показано "+values.size()+" · GeoNames CC BY 4.0"):error);
                for(String[] v:values){TextView item=label(host,v[0]+(v[1].isEmpty()?"":" · "+v[1]),14,INK,true);pad(item,9,8);item.setMinHeight(dp(host,44));item.setMaxLines(2);item.setEllipsize(TextUtils.TruncateAt.END);surface(item,PAPER,12,BORDER,false);item.setFocusable(true);item.setOnClickListener(x->choose(new Selection(v[0],v[1],Long.parseLong(v[3]))));add(results,item,4);}
            });
        });
    }
}
