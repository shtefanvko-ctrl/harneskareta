package org.microcore.genesis.lab;
import android.app.Activity;import android.database.Cursor;import android.database.sqlite.SQLiteDatabase;import android.os.*;import android.view.*;import android.widget.*;import android.text.InputFilter;
import java.io.*;import java.nio.charset.StandardCharsets;import java.security.MessageDigest;import java.util.*;import java.util.concurrent.*;
import static org.microcore.genesis.lab.HomeStyle.*;
/** Full official offline product set; exact code lookup opens one verified shard only. */
final class PackedBarcodePane {
 private static final ExecutorService IO=Executors.newSingleThreadExecutor();
 private final Activity host;private final Runnable exit;private final Handler ui=new Handler(Looper.getMainLooper());private final RegistryQueryEpoch epoch=new RegistryQueryEpoch();
 private final Map<String,File> verified=new HashMap<>();
 private String query="";private boolean closed;private EditText input;private TextView status;private LinearLayout result;
 PackedBarcodePane(Activity host,Bundle b,Runnable exit){this.host=host;this.exit=exit;if(b!=null)query=b.getString("query","");}
 Bundle save(){Bundle b=new Bundle();b.putString("query",query);return b;}
 void close(){closed=true;epoch.advance();}
 View create(){
  LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,8);root.setBackgroundColor(BACK);root.setFocusableInTouchMode(true);
  add(root,sectionHeader(host,"Мировые штрихкоды","Open Food Facts · 4 878 071 код",exit),0);
  add(root,label(host,"Полный мировой справочник, без подтверждения наличия или цены в Казахстане. Точный поиск по коду, ведущие нули сохраняются.",13,MUTED,false),6);
  input=new EditText(host);input.setInputType(android.text.InputType.TYPE_CLASS_PHONE);input.setSingleLine(true);input.setTextSize(16);input.setHint("Штрихкод / код товара");input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(PackedBarcode.MAX_CODE)});input.setText(query);pad(input,12,9);input.setMinHeight(dp(host,48));surface(input,PAPER,16,BORDER,false);add(root,input,6);
  TextView search=label(host,"Найти товар",15,PAPER,true);search.setGravity(Gravity.CENTER);pad(search,10,12);search.setMinHeight(dp(host,48));surface(search,ACCENT,16,0,true);search.setFocusable(true);search.setOnClickListener(v->load());add(root,search,6);
  status=label(host,"Введите полный код с упаковки.",13,MUTED,false);add(root,status,6);
  ScrollView scroll=new ScrollView(host);result=new LinearLayout(host);result.setOrientation(LinearLayout.VERTICAL);scroll.addView(result);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));root.requestFocus();
  if(!query.isEmpty())load();return root;
 }
 private byte[] asset(String name,int max)throws Exception{try(InputStream in=host.getAssets().open(name);ByteArrayOutputStream b=new ByteArrayOutputStream()){byte[] a=new byte[4096];int n;while((n=in.read(a))!=-1){if(b.size()+n>max)throw new IOException("asset size");b.write(a,0,n);}return b.toByteArray();}}
 private static String hash(byte[] b)throws Exception{byte[] a=MessageDigest.getInstance("SHA-256").digest(b);StringBuilder s=new StringBuilder();for(byte x:a)s.append(String.format(Locale.ROOT,"%02x",x&255));return s.toString();}
 private File file(PackedBarcodeShard shard)throws Exception{
  File old=verified.get(shard.base);if(old!=null&&old.isFile()&&old.length()==shard.size)return old;
  String assetDigest=new String(asset(shard.base+".sha256",128),StandardCharsets.UTF_8).trim();if(!assetDigest.equals(shard.sha256))throw new IOException("manifest mismatch");
  File dst=new File(host.getFilesDir(),shard.base+"-"+shard.sha256.substring(0,16)+".sqlite");
  if(!dst.isFile()||dst.length()!=shard.size||!ReferenceCacheInspector.checksum(dst).equals(shard.sha256)){
   if(host.getFilesDir().getUsableSpace()<shard.size+8L*1024*1024)throw new IOException("storage");
   File tmp=File.createTempFile(shard.base,".tmp",host.getFilesDir());try{try(InputStream in=host.getAssets().open(shard.base+".sqlite");FileOutputStream out=new FileOutputStream(tmp)){byte[] b=new byte[8192];int n;long total=0;while((n=in.read(b))!=-1){total+=n;if(total>shard.size)throw new IOException("size");out.write(b,0,n);}if(total!=shard.size)throw new IOException("truncated");out.getFD().sync();}
    if(!shard.sha256.equals(ReferenceCacheInspector.checksum(tmp))||!tmp.renameTo(dst))throw new IOException("checksum");}finally{if(tmp.exists())tmp.delete();}
  }
  verified.put(shard.base,dst);return dst;
 }
 private void load(){
  if(closed)return;String code=input.getText().toString().trim();query=code;int ticket=epoch.advance();result.removeAllViews();
  if(!PackedBarcode.validCode(code)){status.setText("Впишите цифры полного кода. Другие символы не удаляются автоматически.");return;}
  status.setText("Проверяю нужную часть справочника… Первый поиск может занять время.");
  IO.execute(()->{if(!epoch.isCurrent(ticket))return;String[] hit=null;String problem="";
   try{byte[] raw=asset("off-mobile-barcode-shards.json",8192);String digest=new String(asset("off-mobile-barcode-shards.sha256",128),StandardCharsets.UTF_8).trim();if(!hash(raw).equals(digest))throw new IOException("manifest hash");
    List<PackedBarcodeShard> shards=PackedBarcodeShard.parse(new String(raw,StandardCharsets.UTF_8));PackedBarcodeShard shard=PackedBarcodeShard.select(shards,code);
    if(shard!=null){File f=file(shard);if(!epoch.isCurrent(ticket))return;try(SQLiteDatabase db=SQLiteDatabase.openDatabase(f.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY)){
     try(Cursor c=db.rawQuery("SELECT first_code,last_code,records,raw_bytes,payload FROM blocks WHERE prefix=? AND first_code<=? ORDER BY first_code DESC LIMIT 1",new String[]{PackedBarcode.prefix(code),code})){
      if(c.moveToFirst())hit=PackedBarcode.find(code,c.getString(0),c.getString(1),c.getInt(2),c.getInt(3),c.getBlob(4));
     }
    }}
   }catch(Exception e){problem="storage".equals(e.getMessage())?"Недостаточно места для локальной копии. Остальные справочники сохранены.":"Справочник не установлен или не прошёл проверку. Результат неизвестен.";}
   String[] row=hit;String error=problem;ui.post(()->{if(closed||host.isDestroyed()||!epoch.isCurrent(ticket))return;result.removeAllViews();
    if(!error.isEmpty()){status.setText(error);return;}
    if(row==null){status.setText("В этом снимке точный код не найден.");return;}
    status.setText("Найден точный код · справочная запись");
    LinearLayout card=new LinearLayout(host);card.setOrientation(LinearLayout.VERTICAL);pad(card,14,12);surface(card,PAPER,16,BORDER,false);
    add(card,label(host,PackedBarcode.displayName(row[1]),20,INK,true),3);
    add(card,label(host,"Код: "+row[0],14,INK,true),4);
    if(!row[3].isEmpty())add(card,label(host,"Бренд: "+row[3],14,INK,false),3);
    if(!row[2].isEmpty())add(card,label(host,"Количество: "+row[2],14,MUTED,false),3);
    add(card,label(host,"Open Food Facts · ODbL · снимок 24.12.2026. Источник: world.openfoodfacts.org. Не цена и не наличие.",12,MUTED,false),6);add(result,card,5);
   });
  });
 }
}
