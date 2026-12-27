package org.microcore.genesis.lab;
import android.app.Activity;
import android.widget.Toast;
import java.util.Locale;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
/** Inspect only; signed current/previous and personal data are never cleared here. */
final class ReferenceStorageDialog {
 private static final ExecutorService IO=Executors.newSingleThreadExecutor();
 private final Activity host;
 private final KaretaModal modal;
 private boolean reading;
 private int request;
 ReferenceStorageDialog(Activity host){this.host=host;this.modal=new KaretaModal(host);}
 private static String mb(long x){return String.format(Locale.ROOT,"%.1f МиБ",x/1048576.0);}
 // Human labels for the fixed registry group representatives. The
 // actual IDs, selection, source, generation and counts are unchanged.
 static String groupLabel(String id){
  switch(id){
   case "kareta-offline-seed":return "Начальный справочник";
   case "obdex-mobile":return "Коды OBD-II";
   case "national-classifiers":return "Классификаторы Казахстана";
   case "national-geo":return "География и карта";
   case "archive-extras":return "Дополнительный архив";
   case "archive-reference-prices":return "Архив цен услуг";
   case "epa-vehicle-mobile":return "Автомобили EPA";
   case "global-products-mobile":return "Мировой каталог товаров";
   case "historical-fuel-guide-mobile":return "Архив расхода топлива";
   case "kz-food-products-mobile":return "Продукты Казахстана";
   case "national-prices":return "Статистика цен Казахстана";
   case "nhtsa-recall-mobile":return "Отзывные кампании NHTSA";
   case "nhtsa-tsb-packed":return "Бюллетени NHTSA";
   case "onet-mobile":return "Профессии O*NET";
   case "open-observed-prices":return "Наблюдения Open Prices";
   case "open-repair-mobile":return "Архив Open Repair";
   case "vpic-raw":return "Модели автомобилей vPIC";
   case "off-mobile-barcode-shard-01":return "Штрихкоды Open Food Facts";
   default:return "Группа справочника";
  }
 }
 // Only the owning Activity can present a result. Repeated opening is idempotent.
 void dismiss(){request++;reading=false;modal.dismiss();}
 void show(){
  if(reading||modal.isShowing()||host.isFinishing()||host.isDestroyed())return;
  reading=true;final int ticket=++request;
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
    StringBuilder groups=new StringBuilder();
    for(CatalogStorageInventory.Group g:data.groups){
     if(groups.length()>0)groups.append("\n\n");
     groups.append(groupLabel(g.members.get(0))).append(" · ").append(g.members.size()).append(" комп. · ");
     switch(g.source){
      case SIGNED_CURRENT:groups.append("подписан, поколение ").append(g.generation);break;
      case SIGNED_PREVIOUS:groups.append("предыдущий, поколение ").append(g.generation);break;
      case BUNDLED_ARCHIVE:groups.append("встроен, проверка при чтении");break;
      default:groups.append("недоступен");
     }
    }
    List<KaretaModal.Action> cards=new ArrayList<>();
    cards.add(new KaretaModal.Action("bell","Только просмотр","Личные данные, резервные и проверенные снимки не изменяются. Автоочистка отключена.",null));
    cards.add(new KaretaModal.Action("chip","Подписанные проверенные: "+data.current,"Предыдущие проверенные: "+data.previous,null));
    cards.add(new KaretaModal.Action("grid","Встроенные: "+data.bundled,"Проверяются при чтении. Недоступные/не подтверждены: "+data.unavailable,null));
    cards.add(new KaretaModal.Action("activity","Свободно: "+mb(free),"Объём выбранных подписанных файлов: "+mb(data.selectedBytes)+" (не полный размер кэша).",null));
    cards.add(new KaretaModal.Action("orders","Отдельные старые имена файлов: "+legacy.count,mb(legacy.bytes)+" · Происхождение не подтверждено; не удаляются.",null));
    cards.add(new KaretaModal.Action("grid","Состояние по группам",groups.toString(),null));
    KaretaModal.Action[] content=cards.toArray(new KaretaModal.Action[0]);
    host.runOnUiThread(()->{
     if(ticket!=request||host.isFinishing()||host.isDestroyed())return;
     reading=false;modal.show("chip","Хранилище справочников","Справочные компоненты: 19 баз + 9 ресурсов",content);
    });
   }catch(Exception e){host.runOnUiThread(()->{
    if(ticket!=request||host.isFinishing()||host.isDestroyed())return;
    reading=false;modal.show("chip","Хранилище справочников","",
     new KaretaModal.Action("bell","Хранилище не проверено","Ничего не удалено.",null));
   });}
  });
 }
}
