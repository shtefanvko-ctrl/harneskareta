package org.microcore.genesis.lab;
import android.app.Activity;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.text.InputFilter;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import static org.microcore.genesis.lab.HomeStyle.*;
/** One complete signed OFF family (or the original complete sealed APK family).
 * Search reads only the selected shard; no fabricated local stock or price. */
final class PackedBarcodePane {
 private static final String FAMILY="off-attribution", INDEX="off-mobile-barcode-shards";
 private static final String ARCHIVE_INDEX_SHA="3b984751b4135f3b7bb937443239b0c48469740f53476868b24219bba007580d";
 private static final String ARCHIVE_ATT_SHA="1f5338eee5d44562e2dd9921fe2dad5ac178d52e9c676859110492718b65f531";
 private static final ExecutorService IO=Executors.newSingleThreadExecutor();
 private final Activity host;private final CatalogReaderBridge bridge;private final Runnable exit;
 private final Handler ui=new Handler(Looper.getMainLooper());private final RegistryQueryEpoch epoch=new RegistryQueryEpoch();
 private String query="";private boolean closed;private EditText input;private TextView status,provenance,attribution;private LinearLayout result;
 PackedBarcodePane(Activity host,Bundle b,Runnable exit){this.host=host;bridge=new CatalogReaderBridge(host);this.exit=exit;if(b!=null)query=b.getString("query","");}
 Bundle save(){Bundle b=new Bundle();b.putString("query",query);return b;}
 void close(){closed=true;epoch.advance();}
 View create(){
  LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,8);root.setBackgroundColor(ThemeStore.background(root.getContext(),BACK));root.setFocusableInTouchMode(true);
  add(root,sectionHeader(host,"Мировые штрихкоды","Open Food Facts · справочник",exit),0);
  add(root,label(host,"Мировой справочник, без подтверждения наличия или цены в Казахстане. Точный поиск по коду, ведущие нули сохраняются.",13,MUTED,false),6);
  input=new EditText(host);input.setInputType(android.text.InputType.TYPE_CLASS_PHONE);input.setSingleLine(true);input.setTextSize(16);input.setHint("Штрихкод / код товара");input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(PackedBarcode.MAX_CODE)});input.setText(query);pad(input,12,9);input.setMinHeight(dp(host,48));surface(input,PAPER,16,BORDER,false);add(root,input,6);
  TextView search=label(host,"Найти товар",15,PAPER,true);search.setGravity(Gravity.CENTER);pad(search,10,12);search.setMinHeight(dp(host,48));surface(search,ACCENT,16,0,true);search.setFocusable(true);search.setOnClickListener(v->load());add(root,search,6);
  provenance=label(host,"Источник будет проверен при поиске.",13,MUTED,true);add(root,provenance,4);
  Button license=new Button(host);license.setText("Источник и лицензия");add(root,license,2);
  attribution=label(host,"",12,MUTED,false);attribution.setTextIsSelectable(true);attribution.setVisibility(View.GONE);add(root,attribution,2);
  license.setOnClickListener(v->attribution.setVisibility(attribution.getVisibility()==View.GONE?View.VISIBLE:View.GONE));
  status=label(host,"Введите полный код с упаковки.",13,MUTED,false);add(root,status,6);
  ScrollView scroll=new ScrollView(host);result=new LinearLayout(host);result.setOrientation(LinearLayout.VERTICAL);scroll.addView(result);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));root.requestFocus();
  if(!query.isEmpty())load();return root;
 }
 private static byte[] read(InputStream in,int max)throws IOException{try(InputStream source=in;ByteArrayOutputStream b=new ByteArrayOutputStream()){byte[] a=new byte[4096];for(int n;(n=source.read(a))!=-1;){if(b.size()+n>max)throw new IOException("asset size");b.write(a,0,n);}return b.toByteArray();}}
 private static String utf8(byte[] raw)throws IOException{try{return StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(raw)).toString();}catch(java.nio.charset.CharacterCodingException e){throw new IOException("invalid metadata",e);}}
 private static String hash(byte[] b)throws Exception{byte[] a=MessageDigest.getInstance("SHA-256").digest(b);StringBuilder s=new StringBuilder();for(byte x:a)s.append(String.format(Locale.ROOT,"%02x",x&255));return s.toString();}
 private byte[] companion(CatalogReadSelection.Selected chosen,String id,int max)throws Exception{
  // Selection already verified all signed files and semantics on this worker.
  return read(bridge.openCompanion(chosen,id),max);
 }
 private String sidecar(String id)throws Exception{return utf8(read(host.getAssets().open(id+".sha256"),128)).trim();}
 private Path bundledShard(CatalogOffIndex.Shard shard)throws Exception{
  // Exact verified archive index binds shard ID, size, and hash.
  return CatalogSealedArchive.open(host,shard.id,shard.size,shard.sha).toPath();
 }
 private void load(){
  if(closed)return;String code=input.getText().toString().trim();query=code;int ticket=epoch.advance();result.removeAllViews();
  provenance.setText("Источник проверяется…");attribution.setText("");attribution.setVisibility(View.GONE);
  if(!PackedBarcode.validCode(code)){status.setText("Впишите цифры полного кода. Другие символы не удаляются автоматически.");provenance.setText("Источник не проверялся.");return;}
  status.setText("Проверяю семейство справочника…");
  IO.execute(()->{if(!epoch.isCurrent(ticket))return;String[] hit=null;String problem="",source="",licence="";
   try{
    CatalogReadSelection.Selected chosen=bridge.select(FAMILY);
    if(chosen.source==CatalogReadSelection.Source.UNAVAILABLE)throw new IOException("catalog unavailable");
    boolean bundled=chosen.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE;
    byte[] raw=companion(chosen,INDEX,1024*1024),att=companion(chosen,FAMILY,65536);
    if(bundled&&(!ARCHIVE_INDEX_SHA.equals(hash(raw))||!ARCHIVE_INDEX_SHA.equals(sidecar(INDEX))||!ARCHIVE_ATT_SHA.equals(hash(att))))throw new IOException("archive metadata mismatch");
    CatalogOffIndex index=CatalogOffIndex.parse(raw);
    licence=utf8(att);if(licence.trim().isEmpty())throw new IOException("attribution missing");
    if(bundled)for(CatalogOffIndex.Shard s:index.shards)if(!s.sha.equals(sidecar(s.id)))throw new IOException("archive shard metadata mismatch");
    source=(bundled?"Встроенный проверенный архив · ":(chosen.source==CatalogReadSelection.Source.SIGNED_PREVIOUS?"Предыдущий проверенный снимок · ":"Подписанный снимок · ")+chosen.generation+" · "+chosen.manifestDigest.substring(0,12)+" · ")+index.total+" кодов";
    CatalogOffIndex.Shard shard=index.select(code);
    if(!epoch.isCurrent(ticket))return;
    if(shard!=null){Path p=bundled?bundledShard(shard):chosen.signedPath(shard.id);if(!epoch.isCurrent(ticket))return;hit=CatalogOffLookup.readExact(p,code);}
    // No not-found/row/license may survive a changed or no longer verified family.
    bridge.requireStillSelected(chosen,FAMILY);
   }catch(Exception e){hit=null;source="Источник недоступен";licence="";problem="storage".equals(e.getMessage())?"Недостаточно места для локальной копии. Остальные справочники сохранены.":"Справочник не установлен, изменился или не прошёл проверку. Результат неизвестен.";}
   String[] row=hit;String error=problem,verifiedSource=source,verifiedLicence=licence;ui.post(()->{if(closed||host.isDestroyed()||!epoch.isCurrent(ticket))return;result.removeAllViews();
    provenance.setText(verifiedSource);attribution.setText(verifiedLicence);
    if(!error.isEmpty()){status.setText(error);return;}
    if(row==null){status.setText("В этом проверенном снимке точный код не найден.");return;}
    status.setText("Найден точный код · справочная запись");
    LinearLayout card=new LinearLayout(host);card.setOrientation(LinearLayout.VERTICAL);pad(card,14,12);surface(card,PAPER,16,BORDER,false);
    add(card,label(host,PackedBarcode.displayName(row[1]),20,INK,true),3);
    add(card,label(host,"Код: "+row[0],14,INK,true),4);
    if(!row[3].isEmpty())add(card,label(host,"Бренд: "+row[3],14,INK,false),3);
    if(!row[2].isEmpty())add(card,label(host,"Количество: "+row[2],14,MUTED,false),3);
    add(card,label(host,"Open Food Facts · ODbL · Не цена и не наличие.",12,MUTED,false),6);add(result,card,5);
   });
  });
 }
}
