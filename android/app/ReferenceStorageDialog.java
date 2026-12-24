package org.microcore.genesis.lab;
import android.app.Activity;import android.app.AlertDialog;import android.widget.*;
import java.util.*;import java.util.concurrent.*;import java.io.*;import java.nio.charset.StandardCharsets;

final class ReferenceStorageDialog {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static String mb(long x){return String.format(Locale.ROOT,"%.1f МБ",x/1048576.0);}
    private static Map<String,String> expected(Activity a){Map<String,String> m=new HashMap<>();
        for(String base:ReferenceCacheInspector.BASES)try(InputStream in=a.getAssets().open(base+".sha256")){byte[] b=new byte[128];int n=in.read(b);String digest=new String(b,0,n,StandardCharsets.UTF_8).trim();if(digest.matches("[a-f0-9]{64}"))m.put(base,digest);}catch(Exception ignored){}
        return m;
    }
    static void show(Activity host){
        Toast.makeText(host,"Проверяю копии справочников…",Toast.LENGTH_SHORT).show();
        IO.execute(()->{
            try{Map<String,String> current=expected(host);ReferenceCacheInspector.Inventory data=ReferenceCacheInspector.scan(host.getFilesDir(),current);
                host.runOnUiThread(()->{if(host.isFinishing()||host.isDestroyed())return;
                    String msg="Актуальные проверенные копии: "+data.currentCount+" · "+mb(data.currentBytes)+"\nУстаревшие проверенные копии: "+data.old.size()+" · "+mb(data.oldBytes)+"\nНепроверенные копии (не удаляются): "+data.unverifiedCount+"\n\nЛичные данные, текущие справочники и все базы внутри APK не изменяются.";
                    AlertDialog.Builder b=new AlertDialog.Builder(host).setTitle("Хранилище справочников").setMessage(msg).setNegativeButton("Закрыть",null);
                    if(!data.old.isEmpty())b.setPositiveButton("Удалить старые копии",(d,w)->confirm(host,data));
                    b.show();
                });
            }catch(Exception e){host.runOnUiThread(()->Toast.makeText(host,"Хранилище не проверено. Ничего не удалено.",Toast.LENGTH_LONG).show());}
        });
    }
    private static void confirm(Activity host,ReferenceCacheInspector.Inventory data){
        new AlertDialog.Builder(host).setTitle("Удалить только старые копии?").setMessage("До "+mb(data.oldBytes)+". Текущая версия и личные данные сохраняются.").setNegativeButton("Отмена",null).setPositiveButton("Удалить",(d,w)->IO.execute(()->{
            try{long removed=ReferenceCacheInspector.removeConfirmed(host.getFilesDir(),expected(host),data.old);host.runOnUiThread(()->{if(!host.isDestroyed())Toast.makeText(host,"Освобождено: "+mb(removed),Toast.LENGTH_LONG).show();});}
            catch(Exception e){host.runOnUiThread(()->Toast.makeText(host,"Очистка прервана. Проверьте объём повторно.",Toast.LENGTH_LONG).show());}
        })).show();
    }
}
