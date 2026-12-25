package org.microcore.genesis.lab;
import android.app.Activity;import android.app.AlertDialog;import android.widget.*;
import java.util.*;import java.util.concurrent.*;
/** Inspect only; signed current/previous and personal data are never cleared here. */
final class ReferenceStorageDialog {
 private static final ExecutorService IO=Executors.newSingleThreadExecutor();
 private static String mb(long x){return String.format(Locale.ROOT,"%.1f МиБ",x/1048576.0);}
 static void show(Activity host){
  Toast.makeText(host,"Проверяю локальные справочники…",Toast.LENGTH_SHORT).show();
  IO.execute(()->{
   try{
    CatalogReaderBridge bridge=new CatalogReaderBridge(host);
    CatalogStorageInventory data=CatalogStorageInventory.read(new CatalogStorageInventory.Probe(){
     public CatalogReadSelection.Selected select(String id)throws Exception{return bridge.select(id);}
     public void require(CatalogReadSelection.Selected chosen,String id)throws Exception{bridge.requireStillSelected(chosen,id);}
    });
    CatalogStorageInventory.Legacy legacy=CatalogStorageInventory.legacy(host.getFilesDir());
    long free=host.getNoBackupFilesDir().getUsableSpace();
    StringBuilder msg=new StringBuilder("Справочные компоненты (19 баз + 9 ресурсов):\n");
    msg.append("Подписанные проверенные: ").append(data.current).append("\nПредыдущие проверенные: ").append(data.previous).append("\nВстроенные, проверяются при чтении: ").append(data.bundled).append("\nНедоступные/не подтверждены: ").append(data.unavailable)
       .append("\nОбъём выбранных подписанных файлов: ").append(mb(data.selectedBytes)).append(" (не полный размер кэша)")
       .append("\nСвободно на устройстве: ").append(mb(free))
       .append("\n\nОтдельные старые имена файлов: ").append(legacy.count).append(" · ").append(mb(legacy.bytes)).append(" (происхождение не подтверждено; не удаляются).")
       .append("\nЛичные данные, резервные и проверенные снимки не изменяются. Автоочистка отключена до безопасной проверки происхождения.");
    for(CatalogStorageInventory.Group g:data.groups){msg.append("\n\n").append(g.members.get(0)).append(" · ").append(g.members.size()).append(" комп. · ");
     switch(g.source){case SIGNED_CURRENT:msg.append("подписан, поколение ").append(g.generation);break;case SIGNED_PREVIOUS:msg.append("предыдущий, поколение ").append(g.generation);break;case BUNDLED_ARCHIVE:msg.append("встроен, проверка при чтении");break;default:msg.append("недоступен");}
    }
    String message=msg.toString();host.runOnUiThread(()->{if(host.isFinishing()||host.isDestroyed())return;new AlertDialog.Builder(host).setTitle("Хранилище справочников").setMessage(message).setNegativeButton("Закрыть",null).show();});
   }catch(Exception e){host.runOnUiThread(()->{if(!host.isDestroyed())Toast.makeText(host,"Хранилище не проверено. Ничего не удалено.",Toast.LENGTH_LONG).show();});}
  });
 }
}
