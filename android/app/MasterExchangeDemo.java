package org.microcore.genesis.lab;
import java.util.*;
/** Local educational workspace ONLY. No identity, real order, slot reservation, permission or API. */
final class MasterExchangeDemo {
 static final int NEW=0,ACCEPTED=1,DECLINED=2,OFFERED=3,MOVE_PENDING=4,DEFER_PENDING=5,DEFERRED=6,RESUME_PENDING=7;
 static final int BOOKED=0,WORKING=1,PAUSED=2,READY=3,CLOSED=4;
 static final int INCOMING=0,OPEN=1,ANSWERS=2;
 static final int LIMIT_POINTS=6,LIMIT_ORDERS=2;
 static final class Slot{
  final int day,start,duration,points,price;
  Slot(int day,int start,int duration,int points,int price){this.day=day;this.start=start;this.duration=duration;this.points=points;this.price=price;}
  int end(){return start+duration;}
  boolean valid(){return MasterCalendar.validOffset(day)&&start>=0&&start<1440&&duration>=15&&duration<=720&&duration%15==0&&start%15==0&&end()<=1440&&points>=1&&points<=3&&price>0&&price<=100000000;}
  String interval(){return MasterDemoSchedule.time(start)+"–"+MasterDemoSchedule.time(end());}
 }
 static final class Request{
  final String id,client,car,work,icon;final Slot suggested;final boolean open;
  Request(String id,String client,String car,String work,String icon,Slot s,boolean open){this.id=id;this.client=client;this.car=car;this.work=work;this.icon=icon;suggested=s;this.open=open;}
 }
 static final String[] CLIENTS={"Клиент Б.","Клиент М.","Клиент А.","Клиент С.","Клиент Д.","Клиент Е.","Клиент К."};
 static final String[] CARS={"Toyota Corolla · 2014","Hyundai Tucson · 2020","Toyota Camry · 2018","Lada Vesta · 2021","Kia Sportage · 2017","VW Polo · 2019","Renault Logan · 2016"};
 static final String[] ICONS={"owner_parts_engine","owner_parts_engine","owner_parts_suspension","owner_diagnostic_obd","owner_parts_brakes","owner_diagnostic_scan","owner_parts_tools"};
 static final int LEGACY_REQUESTS=6;
 private static Request baselineRequest(int number){
  String id=String.format(Locale.ROOT,"DEMO-%02d",number);
  for(int day=0;day<MasterDemoSchedule.DAYS;day++)for(MasterDemoSchedule.Example e:MasterDemoSchedule.entriesForOffset(day))if(e.id.equals(id))
   return new Request(id,CLIENTS[number],CARS[number],e.work,ICONS[number],new Slot(day,e.start,e.end-e.start,e.points,number==2?24000:12000),false);
  throw new IllegalStateException("missing baseline example "+id);
 }
 static final Request[] REQUESTS={
  new Request("DEMO-07","Клиент Н.","Kia Sportage · 2017","Замена колодок","owner_parts_brakes",new Slot(1,13*60+30,90,1,15000),false),
  new Request("DEMO-08","Клиент Р.","Renault Logan · 2016","Замена термостата","owner_parts_engine",new Slot(1,15*60,90,1,12000),false),
  new Request("DEMO-09","Клиент биржи","Nissan Murano · 2008","Не заводится двигатель","owner_parts_engine",new Slot(1,14*60,120,2,12000),true),
  new Request("DEMO-10","Клиент биржи","Skoda Octavia · 2019","Шум при торможении","owner_parts_brakes",new Slot(2,12*60,60,1,10000),true),
  new Request("DEMO-11","Клиент биржи","Toyota Corolla · 2014","Проверка подвески","owner_parts_suspension",new Slot(3,10*60,90,2,14000),true),
  new Request("DEMO-12","Учебный клиент","Учебный автомобиль","Локальный черновик","owner_service_request",new Slot(1,10*60,90,1,10000),true),baselineRequest(1),baselineRequest(2),baselineRequest(3),baselineRequest(4),baselineRequest(5),baselineRequest(6)};
 static final class Job{
  final String id,client,car,work,icon;final Slot slot;final int phase;
  Job(String id,String client,String car,String work,String icon,Slot s,int phase){this.id=id;this.client=client;this.car=car;this.work=work;this.icon=icon;slot=s;this.phase=phase;}
 }
 MasterSettings settings=MasterSettings.empty();
 private DemoChronology timeline;private RepairExtrasDemo extras;
 void linkExtras(RepairExtrasDemo e){extras=e;}
 RepairExtrasDemo extras(){return extras;}
 Job extraJob(String id){int i=index(id);if(i>=0){Slot held=accepted[i];if(held!=null)return job(id,held.day,0);return null;}for(int day=0;day<MasterDemoSchedule.DAYS;day++){Job j=job(id,day,0);if(j!=null)return j;}return null;}
 boolean extraEligible(String id,boolean executing){Job j=extraJob(id);if(j==null)return false;int i=index(id);if(i>=0&&states[i]!=ACCEPTED)return false;return executing?j.phase==WORKING||j.phase==PAUSED:j.phase==BOOKED||j.phase==WORKING||j.phase==PAUSED;}
 void linkTimeline(DemoChronology t){timeline=t;}
 DemoChronology timeline(){return timeline;}
 private boolean room(){return timeline==null||timeline.room();}
 private void event(DemoChronology.Kind kind,String id,int from,int to,Slot old,Slot proposal,Slot next){if(timeline!=null)timeline.master(kind,id,from,to,old,proposal,next);}
 private Request draft;private static final int DRAFT_INDEX=5;
 final int[] states=new int[REQUESTS.length],phases={CLOSED,WORKING,BOOKED,BOOKED,BOOKED,BOOKED,BOOKED};
 final Slot[] proposals=new Slot[REQUESTS.length],accepted=new Slot[REQUESTS.length],deferred=new Slot[REQUESTS.length];
 final int[] acceptedPhase=new int[REQUESTS.length],initiator=new int[REQUESTS.length];
 {java.util.Arrays.fill(initiator,-1);}
 final String[] notes=new String[REQUESTS.length];
 private void initBaseline(){for(int i=LEGACY_REQUESTS;i<REQUESTS.length;i++){states[i]=ACCEPTED;accepted[i]=REQUESTS[i].suggested;acceptedPhase[i]=phases[i-LEGACY_REQUESTS+1];}}
 MasterExchangeDemo(){initBaseline();}
 MasterExchangeDemo(int[] saved){this(saved,null);}
 MasterExchangeDemo(int[] saved,String[] draftData){
  restoreDraft(draftData);if(saved==null){initBaseline();return;}int base=REQUESTS.length*12+phases.length;if(saved.length!=base+REQUESTS.length*6){saved=legacySnapshot(saved);if(saved==null){initBaseline();return;}}boolean legacy=false,hasActor=true;
  int k=0;for(int i=0;i<REQUESTS.length;i++){
   int st=saved[k++],ph=saved[k++];Slot p=read(saved,k);k+=5;Slot a=read(saved,k);k+=5;
   if(st<NEW||st>RESUME_PENDING||ph<BOOKED||ph>CLOSED)continue;Slot history=legacy?null:read(saved,base+i*5);int actor=hasActor?saved[base+REQUESTS.length*5+i]:pendingState(st)?RoleWorkspacePreview.MASTER:-1;if(pendingState(st)?actor!=RoleWorkspacePreview.MASTER&&actor!=RoleWorkspacePreview.CLIENT:actor!=-1)continue;if(st==OFFERED&&actor!=RoleWorkspacePreview.MASTER)continue;if(st==MOVE_PENDING&&actor==RoleWorkspacePreview.CLIENT&&a==null)continue;
   Request r=requestAt(i);if(r==null)continue;if(i>=LEGACY_REQUESTS&&(st==NEW||st==DECLINED||st==OFFERED||st==MOVE_PENDING&&a==null))continue;
   if(st==ACCEPTED&&(a!=null&&a.valid()&&fits(a,i))){states[i]=st;accepted[i]=a;acceptedPhase[i]=ph;}
   else if(st==DECLINED)states[i]=st;
   else if(st==OFFERED&&r.open&&p!=null&&p.valid()){states[i]=st;proposals[i]=p;}
   else if(st==MOVE_PENDING&&p!=null&&p.valid()&&(!r.open||a!=null)&&(a==null||a.valid()&&fits(a,i))&&(a==null||ph==BOOKED)){states[i]=st;proposals[i]=p;accepted[i]=a;acceptedPhase[i]=ph;}
   else if(st==DEFER_PENDING&&a!=null&&fits(a,i)&&p==null&&history==null&&ph==BOOKED){states[i]=st;accepted[i]=a;}
   else if(st==DEFERRED&&a==null&&p==null&&history!=null&&ph==BOOKED){states[i]=st;deferred[i]=history;}
   else if(st==RESUME_PENDING&&a==null&&p!=null&&history!=null&&p.price==history.price&&p.day>=0&&p.points==changeWeight(history,p.duration)&&ph==BOOKED){states[i]=st;proposals[i]=p;deferred[i]=history;}
   if(states[i]==st)initiator[i]=actor;
  }
  for(int i=1;i<phases.length;i++){int v=saved[k+i];if(v>=BOOKED&&v<=CLOSED)phases[i]=v;}
 }
 String note(String id){int i=index(id);return i<0||notes[i]==null?"":notes[i];}
 String[] notesSnapshot(){return notes.clone();}
 void restoreNotes(String[] values){if(values==null||values.length!=notes.length)return;for(int i=0;i<notes.length;i++)if(states[i]==OFFERED||states[i]==MOVE_PENDING||states[i]==ACCEPTED||states[i]==DEFER_PENDING||states[i]==DEFERRED||states[i]==RESUME_PENDING)notes[i]=cleanNote(values[i]);}
 private static String cleanNote(String text){if(text==null)return "";String result=text.trim();return result.length()<=160?result:result.substring(0,160);}
 private static Slot read(int[] x,int k){Slot s=new Slot(x[k],x[k+1],x[k+2],x[k+3],x[k+4]);return s.valid()?s:null;}
 private static void put(int[] x,int k,Slot s){if(s==null){x[k]=Integer.MIN_VALUE;return;}x[k]=s.day;x[k+1]=s.start;x[k+2]=s.duration;x[k+3]=s.points;x[k+4]=s.price;}
 int[] snapshot(){int[] x=new int[REQUESTS.length*18+phases.length];int k=0;for(int i=0;i<REQUESTS.length;i++){x[k++]=states[i];x[k++]=acceptedPhase[i];put(x,k,proposals[i]);k+=5;put(x,k,accepted[i]);k+=5;}System.arraycopy(phases,0,x,k,phases.length);k+=phases.length;for(Slot old:deferred){put(x,k,old);k+=5;}System.arraycopy(initiator,0,x,k,initiator.length);return x;}
 static boolean pendingState(int st){return st==OFFERED||st==MOVE_PENDING||st==DEFER_PENDING||st==RESUME_PENDING;}
 static int[] legacySnapshot(int[] old){
  int oldBase=LEGACY_REQUESTS*12+7,oldHistory=oldBase+LEGACY_REQUESTS*5,oldActors=oldHistory+LEGACY_REQUESTS;
  if(old==null||old.length!=oldBase&&old.length!=oldHistory&&old.length!=oldActors)return null;
  int base=REQUESTS.length*12+7,history=base+REQUESTS.length*5;int[] next=new int[history+REQUESTS.length];
  System.arraycopy(old,0,next,0,LEGACY_REQUESTS*12);System.arraycopy(old,LEGACY_REQUESTS*12,next,REQUESTS.length*12,7);
  for(int k=base;k<history;k+=5)next[k]=Integer.MIN_VALUE;
  if(old.length>=oldHistory)System.arraycopy(old,oldBase,next,base,LEGACY_REQUESTS*5);
  java.util.Arrays.fill(next,history,next.length,-1);
  for(int i=0;i<LEGACY_REQUESTS;i++)next[history+i]=old.length==oldActors?old[oldHistory+i]:pendingState(old[i*12])?RoleWorkspacePreview.MASTER:-1;
  for(int i=LEGACY_REQUESTS;i<REQUESTS.length;i++){
   int ph=old[LEGACY_REQUESTS*12+i-LEGACY_REQUESTS+1];if(ph<BOOKED||ph>CLOSED)return null;
   int k=i*12;next[k]=ACCEPTED;next[k+1]=ph;put(next,k+2,null);put(next,k+7,REQUESTS[i].suggested);
  }
  return next;
 }
 private boolean baselineChanged(int i){if(i<LEGACY_REQUESTS)return true;if(states[i]!=ACCEPTED)return true;Slot a=accepted[i],b=REQUESTS[i].suggested;return a==null||a.day!=b.day||a.start!=b.start||a.duration!=b.duration||a.points!=b.points||a.price!=b.price;}
 boolean fixedConsistent(){for(int i=LEGACY_REQUESTS;i<REQUESTS.length;i++)if((accepted[i]==null&&deferred[i]==null)||phases[i-LEGACY_REQUESTS+1]!=acceptedPhase[i])return false;return true;}
 static int index(String id){for(int i=0;i<REQUESTS.length;i++)if(REQUESTS[i].id.equals(id))return i;return -1;}
 private Request requestAt(int index){return index<0||index>=REQUESTS.length?null:index==DRAFT_INDEX?draft:REQUESTS[index];}
 Request request(String id){return requestAt(index(id));}
 boolean hasDraft(){return draft!=null;}
 boolean createDraft(String service,String car,int day,int start){
  if(!room()||draft!=null||service==null||car==null||service.trim().isEmpty()||service.length()>120||car.trim().isEmpty()||car.length()>80||service.matches("(?s).*[\\p{Cc}\\p{Cf}].*")||car.matches("(?s).*[\\p{Cc}\\p{Cf}].*")||day<0||!MasterCalendar.validOffset(day))return false;
  Slot s=new Slot(day,start,90,1,10000);if(!s.valid())return false;draft=new Request("DEMO-12","Учебный клиент",car.trim(),service.trim(),"owner_service_request",s,true);event(DemoChronology.Kind.DRAFT,"DEMO-12",-1,NEW,null,s,null);return true;
 }
 private void restoreDraft(String[] data){if(data==null||data.length!=4)return;try{createDraft(data[0],data[1],Integer.parseInt(data[2]),Integer.parseInt(data[3]));}catch(RuntimeException invalid){draft=null;}}
 String[] draftSnapshot(){return draft==null?null:new String[]{draft.work,draft.car,Integer.toString(draft.suggested.day),Integer.toString(draft.suggested.start)};}
 int state(String id){int i=index(id);return i<0?NEW:states[i];}
 Slot proposal(String id){int i=index(id);return i<0?null:proposals[i];}
 Slot held(String id){int i=index(id);return i<0?null:accepted[i];}
 int initiator(String id){int i=index(id);return i<0?-1:initiator[i];}
 Slot deferred(String id){int i=index(id);return i<0?null:deferred[i];}
 boolean canDefer(String id){int i=index(id);return i>=0&&states[i]==ACCEPTED&&accepted[i]!=null&&acceptedPhase[i]==BOOKED&&room();}
 boolean defer(String id){return proposeDefer(RoleWorkspacePreview.MASTER,id);}
 boolean clientDefer(String id){return proposeDefer(RoleWorkspacePreview.CLIENT,id);}
 private boolean proposeDefer(int role,String id){int i=index(id);if(!canDefer(id))return false;states[i]=DEFER_PENDING;initiator[i]=role;event(role==RoleWorkspacePreview.CLIENT?DemoChronology.Kind.CLIENT_DEFER:DemoChronology.Kind.DEFER_PROPOSE,id,ACCEPTED,DEFER_PENDING,accepted[i],null,accepted[i]);return true;}
 boolean resume(String id,Slot slot,String note){return proposeResume(RoleWorkspacePreview.MASTER,id,slot,note);}
 boolean clientResume(String id,Slot slot){return proposeResume(RoleWorkspacePreview.CLIENT,id,slot,"");}
 private boolean proposeResume(int role,String id,Slot slot,String note){int i=index(id);if(!room()||i<0||states[i]!=DEFERRED||deferred[i]==null||slot==null||!slot.valid()||slot.day<0||slot.price!=deferred[i].price||slot.points!=changeWeight(deferred[i],slot.duration)||!fits(slot,i)||role==RoleWorkspacePreview.CLIENT&&slot.duration!=deferred[i].duration)return false;proposals[i]=slot;states[i]=RESUME_PENDING;initiator[i]=role;notes[i]=cleanNote(note);event(role==RoleWorkspacePreview.CLIENT?DemoChronology.Kind.CLIENT_RESUME:DemoChronology.Kind.RESUME_PROPOSE,id,DEFERRED,RESUME_PENDING,deferred[i],slot,null);return true;}
 static int pointWeight(int duration){return duration<=90?1:duration<=180?2:3;}
 static int changeWeight(Slot original,int duration){return original!=null&&original.duration==duration?original.points:pointWeight(duration);}
 boolean accept(String id){int i=index(id);if(!room()||i<0||requestAt(i)==null||requestAt(i).open||states[i]!=NEW)return false;Slot s=requestAt(i).suggested;if(!fits(s,i))return false;states[i]=ACCEPTED;accepted[i]=s;acceptedPhase[i]=BOOKED;event(DemoChronology.Kind.ACCEPT,id,NEW,ACCEPTED,null,null,s);return true;}
 boolean decline(String id){int i=index(id);if(!room()||i<0||requestAt(i)==null||requestAt(i).open||states[i]!=NEW&&!(states[i]==MOVE_PENDING&&accepted[i]==null&&initiator[i]==RoleWorkspacePreview.MASTER))return false;int prev=states[i];Slot offered=proposals[i];states[i]=DECLINED;proposals[i]=null;notes[i]=null;initiator[i]=-1;event(DemoChronology.Kind.DECLINE,id,prev,DECLINED,null,offered,null);return true;}
 boolean move(String id,Slot s){return move(id,s,"");}
 boolean move(String id,Slot s,String note){return proposeMove(RoleWorkspacePreview.MASTER,id,s,note);}
 boolean clientMove(String id,Slot s){return proposeMove(RoleWorkspacePreview.CLIENT,id,s,"");}
 private boolean proposeMove(int role,String id,Slot s,String note){int i=index(id);if(!room()||i<0||requestAt(i)==null||(requestAt(i).open&&accepted[i]==null)||(states[i]!=NEW&&states[i]!=ACCEPTED&&states[i]!=MOVE_PENDING)||states[i]==MOVE_PENDING&&initiator[i]!=role||role==RoleWorkspacePreview.CLIENT&&(states[i]!=ACCEPTED||accepted[i]==null||s==null||s.duration!=accepted[i].duration)||s==null||!s.valid()||s.price!=(accepted[i]==null?requestAt(i).suggested.price:accepted[i].price)||s.day<0||s.points!=changeWeight(accepted[i]==null?requestAt(i).suggested:accepted[i],s.duration)||!fits(s,i)||accepted[i]!=null&&acceptedPhase[i]!=BOOKED)return false;int prev=states[i];proposals[i]=s;states[i]=MOVE_PENDING;initiator[i]=role;notes[i]=cleanNote(note);event(role==RoleWorkspacePreview.CLIENT?DemoChronology.Kind.CLIENT_MOVE:DemoChronology.Kind.MOVE,id,prev,MOVE_PENDING,accepted[i],s,accepted[i]);return true;}
 boolean offer(String id,Slot s){return offer(id,s,"");}
 boolean offer(String id,Slot s,String note){int i=index(id);if(!room()||i<0||requestAt(i)==null||!requestAt(i).open||states[i]!=NEW||s==null||!s.valid()||s.day<0||s.points!=pointWeight(s.duration)||!fits(s,i))return false;proposals[i]=s;states[i]=OFFERED;initiator[i]=RoleWorkspacePreview.MASTER;notes[i]=cleanNote(note);event(DemoChronology.Kind.OFFER,id,NEW,OFFERED,null,s,null);return true;}
 /** Local preview of a client-side decision. UI exposes this only in the client cabinet.
      A rejected/withdrawn move never releases an already held interval. */
 boolean clientDecision(String id,boolean approve){return decide(RoleWorkspacePreview.CLIENT,id,approve);}
 boolean masterDecision(String id,boolean approve){return decide(RoleWorkspacePreview.MASTER,id,approve);}
 private boolean decide(int role,String id,boolean approve){
  int i=index(id);if(!room()||i<0||requestAt(i)==null||!pendingState(states[i])||initiator[i]!=1-role)return false;
  boolean master=role==RoleWorkspacePreview.MASTER;int prev=states[i];Slot old=accepted[i],offered=proposals[i];
  if(prev==DEFER_PENDING){
   if(old==null||acceptedPhase[i]!=BOOKED)return false;
   if(approve){deferred[i]=old;accepted[i]=null;states[i]=DEFERRED;}else states[i]=ACCEPTED;
   notes[i]=null;initiator[i]=-1;event(master?(approve?DemoChronology.Kind.MASTER_DEFER_AGREE:DemoChronology.Kind.MASTER_DEFER_REFUSE):(approve?DemoChronology.Kind.DEFER_AGREE:DemoChronology.Kind.DEFER_REFUSE),id,prev,states[i],old,null,accepted[i]);return true;
  }
  if(prev==RESUME_PENDING){
   if(deferred[i]==null||offered==null||approve&&!fits(offered,i))return false;
   Slot historical=deferred[i];if(approve){accepted[i]=offered;acceptedPhase[i]=BOOKED;deferred[i]=null;states[i]=ACCEPTED;}else states[i]=DEFERRED;
   proposals[i]=null;notes[i]=null;initiator[i]=-1;event(master?(approve?DemoChronology.Kind.MASTER_RESUME_AGREE:DemoChronology.Kind.MASTER_RESUME_REFUSE):(approve?DemoChronology.Kind.RESUME_AGREE:DemoChronology.Kind.RESUME_REFUSE),id,prev,states[i],historical,offered,accepted[i]);return true;
  }
  if((prev!=OFFERED&&prev!=MOVE_PENDING)||offered==null||master&&prev!=MOVE_PENDING)return false;
  if(approve){if(!fits(offered,i))return false;accepted[i]=offered;acceptedPhase[i]=BOOKED;states[i]=ACCEPTED;}
  else states[i]=accepted[i]!=null?ACCEPTED:prev==OFFERED?DECLINED:NEW;
  proposals[i]=null;notes[i]=null;initiator[i]=-1;event(master?(approve?DemoChronology.Kind.MASTER_MOVE_AGREE:DemoChronology.Kind.MASTER_MOVE_REFUSE):(approve?DemoChronology.Kind.AGREE:DemoChronology.Kind.REFUSE),id,prev,states[i],old,offered,accepted[i]);return true;
 }
 boolean withdraw(String id){return withdrawBy(RoleWorkspacePreview.MASTER,id);}
 boolean clientWithdraw(String id){return withdrawBy(RoleWorkspacePreview.CLIENT,id);}
 private boolean withdrawBy(int role,String id){
  int i=index(id);if(!room()||i<0||requestAt(i)==null||initiator[i]!=role)return false;
  boolean client=role==RoleWorkspacePreview.CLIENT;int prev=states[i];Slot offered=proposals[i];
  if(prev==DEFER_PENDING){states[i]=ACCEPTED;notes[i]=null;initiator[i]=-1;event(client?DemoChronology.Kind.CLIENT_DEFER_WITHDRAW:DemoChronology.Kind.DEFER_WITHDRAW,id,prev,ACCEPTED,accepted[i],null,accepted[i]);return true;}
  if(prev==RESUME_PENDING){states[i]=DEFERRED;proposals[i]=null;notes[i]=null;initiator[i]=-1;event(client?DemoChronology.Kind.CLIENT_RESUME_WITHDRAW:DemoChronology.Kind.RESUME_WITHDRAW,id,prev,DEFERRED,deferred[i],offered,null);return true;}
  if(prev!=OFFERED&&prev!=MOVE_PENDING)return false;
  states[i]=accepted[i]==null?NEW:ACCEPTED;proposals[i]=null;notes[i]=null;initiator[i]=-1;event(client?DemoChronology.Kind.CLIENT_MOVE_WITHDRAW:DemoChronology.Kind.WITHDRAW,id,prev,states[i],accepted[i],offered,accepted[i]);return true;
 }
 List<Request> awaitingClient(){return awaiting(RoleWorkspacePreview.CLIENT);}
 List<Request> awaitingMaster(){return awaiting(RoleWorkspacePreview.MASTER);}
 private List<Request> awaiting(int role){ArrayList<Request> out=new ArrayList<>();for(int i=0;i<REQUESTS.length;i++)if(pendingState(states[i])&&initiator[i]==1-role&&requestAt(i)!=null)out.add(requestAt(i));return out;}
 /** Actual accepted/deferred local orders; pending offers without accepted booking are separate. */
 List<Request> clientOrders(){
  ArrayList<Request> out=new ArrayList<>();for(int i=0;i<REQUESTS.length;i++){Request r=requestAt(i);if(r!=null&&(accepted[i]!=null||deferred[i]!=null))out.add(r);}
  out.sort(Comparator.comparingInt((Request r)->clientOrderGroup(r.id)).thenComparingInt(r->{Slot s=held(r.id);return s==null?deferred(r.id).day:s.day;}).thenComparingInt(r->{Slot s=held(r.id);return s==null?deferred(r.id).start:s.start;}).thenComparing(r->r.id));
  return Collections.unmodifiableList(out);
 }
 // 0 active, 1 ready, 2 booked/queued changes, 3 deferred, 4 completed
 int clientOrderGroup(String id){int i=index(id);if(i<0)return 4;if(deferred[i]!=null)return 3;int phase=acceptedPhase[i];return phase==WORKING||phase==PAUSED?0:phase==READY?1:phase==CLOSED?4:2;}
 boolean clientCanChange(String id){int i=index(id);return i>=0&&states[i]==ACCEPTED&&accepted[i]!=null&&acceptedPhase[i]==BOOKED;}
 String clientOrderStatus(String id){int i=index(id);if(i<0)return "Архивный пример";if(states[i]!=ACCEPTED)return status(states[i]);return phase(acceptedPhase[i])+" · ДЕМО";}
 List<Request> clientChangeOptions(){ArrayList<Request> out=new ArrayList<>();for(int i=0;i<REQUESTS.length;i++){Request r=requestAt(i);if(r!=null&&(states[i]==ACCEPTED&&acceptedPhase[i]==BOOKED||states[i]==DEFERRED||pendingState(states[i])&&initiator[i]==RoleWorkspacePreview.CLIENT))out.add(r);}return out;}
 List<Request> deferredRequests(){ArrayList<Request> list=new ArrayList<>();for(int i=0;i<REQUESTS.length;i++)if(states[i]==DEFERRED&&requestAt(i)!=null)list.add(requestAt(i));return list;}
 List<Slot> occupied(int day,int exclude){ArrayList<Slot> rows=new ArrayList<>();for(int i=0;i<accepted.length;i++)if(i!=exclude&&accepted[i]!=null&&accepted[i].day==day)rows.add(accepted[i]);return rows;}
 boolean fits(Slot s,int exclude){if(s==null||!s.valid()||!settings.allows(s))return false;List<Slot> rows=occupied(s.day,exclude);for(int m=s.start;m<s.end();m++){int count=1,p=s.points;for(Slot q:rows)if(q.start<=m&&m<q.end()){count++;p+=q.points;}if(count>LIMIT_ORDERS||p>LIMIT_POINTS)return false;}return true;}
 int peak(int day,boolean points){List<Slot> rows=occupied(day,-1);int max=0;for(Slot at:rows){int count=0;for(Slot q:rows)if(q.start<=at.start&&at.start<q.end())count+=points?q.points:1;max=Math.max(max,count);}return max;}
 int pending(int day){int n=0;for(int i=0;i<REQUESTS.length;i++){Request r=requestAt(i);if(r==null)continue;if(states[i]==NEW&&!r.open&&r.suggested.day==day)n+=r.suggested.points;else if((states[i]==OFFERED||states[i]==MOVE_PENDING||states[i]==RESUME_PENDING)&&proposals[i]!=null&&proposals[i].day==day)n+=proposals[i].points;}return n;}
 boolean hasEntries(int day){return day==-1||!occupied(day,-1).isEmpty()||pending(day)>0;}
 List<Request> requests(int day,int filter){ArrayList<Request> list=new ArrayList<>();for(int i=0;i<REQUESTS.length;i++){Request r=requestAt(i);if(r==null)continue;int st=states[i];if(filter==INCOMING&&!r.open&&st==NEW&&r.suggested.day==day||filter==OPEN&&r.open&&st==NEW&&r.suggested.day==day||filter==ANSWERS&&st!=NEW&&baselineChanged(i))list.add(r);}return list;}
 List<Job> jobs(int day,int linkedStage){ArrayList<Job> out=new ArrayList<>();if(day==-1)for(MasterDemoSchedule.Example e:MasterDemoSchedule.entriesForOffset(day))out.add(new Job(e.id,CLIENTS[0],CARS[0],e.work,ICONS[0],new Slot(day,e.start,e.end-e.start,e.points,12000),CLOSED));
  for(int i=0;i<accepted.length;i++)if(accepted[i]!=null&&accepted[i].day==day){Request r=requestAt(i);if(r==null)continue;out.add(new Job(r.id,r.client,r.car,r.work,r.icon,accepted[i],acceptedPhase[i]));}out.sort(java.util.Comparator.comparingInt((Job j)->j.slot.start).thenComparing(j->j.id));return out;}
 Job job(String id,int day,int linkedStage){for(Job j:jobs(day,linkedStage))if(j.id.equals(id))return j;return null;}
 boolean transition(String id,int day,int desired,int linkedStage){Job j=job(id,day,linkedStage);if(!room()||j==null||desired==READY&&extras!=null&&!extras.resolved(id))return false;if(!(j.phase==BOOKED&&desired==WORKING||j.phase==WORKING&&(desired==PAUSED||desired==READY)||j.phase==PAUSED&&desired==WORKING))return false;int i=index(id);if(i>=0){if(states[i]!=ACCEPTED)return false;acceptedPhase[i]=desired;if(i>=LEGACY_REQUESTS)phases[i-LEGACY_REQUESTS+1]=desired;}else phases[Integer.parseInt(id.substring(5))]=desired;event(desired==WORKING?DemoChronology.Kind.WORK:desired==PAUSED?DemoChronology.Kind.PAUSE:DemoChronology.Kind.READY,id,j.phase,desired,j.slot,null,j.slot);return true;}
 List<Job> readyForClient(){ArrayList<Job> out=new ArrayList<>();Set<Integer> days=new TreeSet<>();for(int i=0;i<MasterDemoSchedule.DAYS;i++)days.add(i);for(Slot a:accepted)if(a!=null)days.add(a.day);for(int day:days)for(Job j:jobs(day,0))if(j.phase==READY)out.add(j);return out;}
 boolean confirmReceipt(int role,String id,int day,boolean partsResolved){Job j=job(id,day,0);if(!room()||role!=RoleWorkspacePreview.CLIENT||!partsResolved||extras!=null&&!extras.resolved(id)||j==null||j.phase!=READY)return false;int i=index(id);if(i>=0){acceptedPhase[i]=CLOSED;if(i>=LEGACY_REQUESTS)phases[i-LEGACY_REQUESTS+1]=CLOSED;}else phases[Integer.parseInt(id.substring(5))]=CLOSED;event(DemoChronology.Kind.RECEIPT,id,READY,CLOSED,j.slot,null,j.slot);return true;}
 static String status(int st){switch(st){case ACCEPTED:return "Одобрено · ДЕМО";case DECLINED:return "Отклонено · ДЕМО";case OFFERED:return "Предложено клиенту · ДЕМО";case MOVE_PENDING:return "Перенос ожидает согласия · ДЕМО";case DEFER_PENDING:return "Отложение ожидает согласия · ДЕМО";case DEFERRED:return "Отложено · ДЕМО";case RESUME_PENDING:return "Возобновление ожидает согласия · ДЕМО";default:return "Ожидает решения";}}
 static String phase(int p){switch(p){case WORKING:return "В работе";case PAUSED:return "Пауза";case READY:return "Готов · ждёт клиента";case CLOSED:return "Завершён";default:return "Ожидает визита";}}
}
