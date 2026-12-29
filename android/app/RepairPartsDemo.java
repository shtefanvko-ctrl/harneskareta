package org.microcore.genesis.lab;
import java.util.*;
/** Local synthetic part orders. No real item, customer, VIN, purchase, stock or role grant. */
final class RepairPartsDemo {
 static final int REQUESTED=0,QUOTED=1,APPROVED=2,RESERVED=3,PACKED=4,ISSUED=5,RECEIVED=6,DECLINED=7,CANCELLED=8,UNAVAILABLE=9,RETURN_REQUESTED=10,RETURNED=11;
 static final int MAX_RECORDS=48,MAX_QTY=6,MAX_PRICE=10000000,MAX_ATTEMPTS=6,WIDTH=6;
 static final class Part{
  final int id,stock,price,cell;final String title,sku,icon;
  Part(int i,String t,String s,String a,int stock,int price,int cell){id=i;title=t;sku=s;icon=a;this.stock=stock;this.price=price;this.cell=cell;}
 }
 static final Part[] PARTS={
  new Part(0,"Масляный фильтр","DEMO-FILTER","owner_parts_engine",6,3500,0),
  new Part(1,"Тормозные колодки","DEMO-BRAKE","owner_parts_brakes",4,12500,1),
  new Part(2,"Щётки стеклоочистителя","DEMO-WIPER","owner_parts_body",8,2800,2),
  new Part(3,"Сайлентблок","DEMO-BUSH","owner_parts_suspension",6,7500,3),
  new Part(4,"Термостат","DEMO-THERMO","owner_parts_engine",3,9000,4),
  new Part(5,"Свечи зажигания","DEMO-PLUG","owner_parts_engine",12,2500,5)};
 static final class Entry{
  final int repair,part,qty,state,unitPrice,attempt;
  Entry(int repair,int part,int qty,int state,int price,int attempt){this.repair=repair;this.part=part;this.qty=qty;this.state=state;unitPrice=price;this.attempt=attempt;}
  String repairId(){return String.format(Locale.ROOT,"DEMO-%02d",repair);}
  String id(){return requestId(repairId(),part,attempt);}
  long total(){return (long)qty*unitPrice;}
 }
 private DemoChronology timeline;
 void linkTimeline(DemoChronology t){timeline=t;}
 DemoChronology timeline(){return timeline;}
 private boolean room(){return timeline==null||timeline.room();}
 private void event(DemoChronology.Kind k,Entry old,Entry next){if(timeline!=null)timeline.part(k,old,next);}
 private final ArrayList<Entry> rows=new ArrayList<>();
 RepairPartsDemo(){}
 RepairPartsDemo(int[] saved){
  if(saved==null||saved.length%WIDTH!=0||saved.length>MAX_RECORDS*WIDTH)return;
  for(int i=0;i<saved.length;i+=WIDTH){Entry e=new Entry(saved[i],saved[i+1],saved[i+2],saved[i+3],saved[i+4],saved[i+5]);Entry prior=latest(e.repair,e.part);if(!valid(e)||find(e.id())!=null||(prior==null?e.attempt!=1:e.attempt!=prior.attempt+1||!retryTerminal(prior.state))){rows.clear();return;}rows.add(e);}
  for(Part p:PARTS)if(available(p.id)<0){rows.clear();return;}
 }
 static String requestId(String repairId,int part,int attempt){return repairId+"-P"+(part+1)+(attempt==1?"":"-A"+attempt);}
 static boolean retryTerminal(int state){return state==DECLINED||state==CANCELLED||state==UNAVAILABLE||state==RETURNED;}
 static int[] legacy(int[] old){if(old==null||old.length%5!=0||old.length>MAX_RECORDS*5)return null;int[] out=new int[old.length/5*WIDTH];for(int i=0,j=0;i<old.length;i+=5,j+=WIDTH){System.arraycopy(old,i,out,j,5);out[j+5]=1;}return out;}
 private Entry latest(int repair,int part){Entry last=null;for(Entry e:rows)if(e.repair==repair&&e.part==part)last=e;return last;}
 boolean canRetry(String id){Entry e=find(id);return e!=null&&retryTerminal(e.state)&&latest(e.repair,e.part)==e&&e.attempt<MAX_ATTEMPTS&&rows.size()<MAX_RECORDS&&room();}
 static int repairNumber(String id){if(id==null||!id.matches("DEMO-(0[1-9]|1[012])"))return -1;return Integer.parseInt(id.substring(5));}
 static boolean validPart(int n){return n>=0&&n<PARTS.length;}
 static boolean valid(Entry e){return e!=null&&e.repair>=1&&e.repair<=12&&e.attempt>=1&&e.attempt<=MAX_ATTEMPTS&&validPart(e.part)&&e.qty>=1&&e.qty<=MAX_QTY&&e.state>=REQUESTED&&e.state<=RETURNED&&((e.state==REQUESTED||e.state==CANCELLED)?e.unitPrice==0:e.unitPrice>0&&e.unitPrice<=MAX_PRICE);}
 int[] snapshot(){int[] x=new int[rows.size()*WIDTH];int i=0;for(Entry e:rows){x[i++]=e.repair;x[i++]=e.part;x[i++]=e.qty;x[i++]=e.state;x[i++]=e.unitPrice;x[i++]=e.attempt;}return x;}
 List<Entry> entries(){return Collections.unmodifiableList(new ArrayList<>(rows));}
 List<Entry> forRepair(String id){int n=repairNumber(id);ArrayList<Entry> found=new ArrayList<>();for(Entry e:rows)if(e.repair==n)found.add(e);return found;}
 boolean resolved(String repair){for(Entry e:forRepair(repair))if(e.state!=RECEIVED&&!retryTerminal(e.state))return false;return true;}
 Entry find(String id){for(Entry e:rows)if(e.id().equals(id))return e;return null;}
 int reserved(int part){int sum=0;for(Entry e:rows)if(e.part==part&&(e.state==RESERVED||e.state==PACKED))sum+=e.qty;return sum;}
 int issued(int part){int sum=0;for(Entry e:rows)if(e.part==part&&(e.state==ISSUED||e.state==RECEIVED||e.state==RETURN_REQUESTED))sum+=e.qty;return sum;}
 int available(int part){return validPart(part)?PARTS[part].stock-reserved(part)-issued(part):0;}
 boolean request(int role,String repair,int part,int qty,boolean repairAccepted){
  int job=repairNumber(repair);Entry prior=latest(job,part);if(prior!=null&&!canRetry(prior.id()))return false;Entry e=new Entry(job,part,qty,REQUESTED,0,prior==null?1:prior.attempt+1);
  if(!room()||role!=RoleWorkspacePreview.MASTER||!repairAccepted||!valid(e)||rows.size()>=MAX_RECORDS||find(e.id())!=null)return false;rows.add(e);event(DemoChronology.Kind.PART_REQUEST,null,e);return true;
 }
 boolean quote(int role,String id,int unitPrice){Entry e=find(id);if(role!=RoleWorkspacePreview.SHOP||e==null||e.state!=REQUESTED||unitPrice<1||unitPrice>MAX_PRICE)return false;return replace(e,QUOTED,unitPrice);}
 boolean decide(int role,String id,boolean agree){Entry e=find(id);if(role!=RoleWorkspacePreview.CLIENT||e==null||e.state!=QUOTED)return false;return replace(e,agree?APPROVED:DECLINED,e.unitPrice);}
 boolean reserve(int role,String id){Entry e=find(id);if(role!=RoleWorkspacePreview.SHOP||e==null||e.state!=APPROVED||available(e.part)<e.qty)return false;return replace(e,RESERVED,e.unitPrice);}
 /** An approved quote is not a reservation. Only the shop can record a verified demo shortage before reserve. */
 boolean unavailable(int role,String id){Entry e=find(id);if(role!=RoleWorkspacePreview.SHOP||e==null||e.state!=APPROVED||available(e.part)>=e.qty)return false;return replace(e,UNAVAILABLE,e.unitPrice);}
 boolean pack(int role,String id){return step(role,RoleWorkspacePreview.SHOP,id,RESERVED,PACKED);}
 boolean issue(int role,String id){return step(role,RoleWorkspacePreview.SHOP,id,PACKED,ISSUED);}
 boolean receive(int role,String id){return step(role,RoleWorkspacePreview.MASTER,id,ISSUED,RECEIVED);}
 boolean requestReturn(int role,String id){return step(role,RoleWorkspacePreview.MASTER,id,RECEIVED,RETURN_REQUESTED);}
 boolean confirmReturn(int role,String id){return step(role,RoleWorkspacePreview.SHOP,id,RETURN_REQUESTED,RETURNED);}
 boolean cancel(int role,String id){Entry e=find(id);if(role!=RoleWorkspacePreview.MASTER||e==null||e.state!=REQUESTED)return false;return replace(e,CANCELLED,0);}
 private boolean step(int role,int required,String id,int old,int next){Entry e=find(id);return role==required&&e!=null&&e.state==old&&replace(e,next,e.unitPrice);}
 private boolean replace(Entry e,int state,int price){if(!room())return false;int i=rows.indexOf(e);Entry n=new Entry(e.repair,e.part,e.qty,state,price,e.attempt);if(i<0||!valid(n))return false;rows.set(i,n);DemoChronology.Kind k;switch(state){case QUOTED:k=DemoChronology.Kind.PART_QUOTE;break;case APPROVED:k=DemoChronology.Kind.PART_AGREE;break;case DECLINED:k=DemoChronology.Kind.PART_REFUSE;break;case UNAVAILABLE:k=DemoChronology.Kind.PART_UNAVAILABLE;break;case RESERVED:k=DemoChronology.Kind.PART_RESERVE;break;case PACKED:k=DemoChronology.Kind.PART_PACK;break;case ISSUED:k=DemoChronology.Kind.PART_ISSUE;break;case RECEIVED:k=DemoChronology.Kind.PART_RECEIVE;break;case RETURN_REQUESTED:k=DemoChronology.Kind.PART_RETURN_REQUEST;break;case RETURNED:k=DemoChronology.Kind.PART_RETURN_CONFIRM;break;default:k=DemoChronology.Kind.PART_CANCEL;}event(k,e,n);return true;}
 static String status(int state){switch(state){case QUOTED:return "Цена предложена";case APPROVED:return "Согласовано клиентом";case RESERVED:return "Зарезервировано";case PACKED:return "Собрано";case ISSUED:return "Выдано магазином";case RECEIVED:return "Получено мастером";case DECLINED:return "Клиент отклонил";case CANCELLED:return "Запрос отозван";case UNAVAILABLE:return "Магазин не может поставить · нет резерва";case RETURN_REQUESTED:return "Возврат запрошен · ожидается приём";case RETURNED:return "Возвращено в учебный склад";default:return "Запрошено мастером";}}
}
