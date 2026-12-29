package org.microcore.genesis.lab;
import java.util.*;
import org.json.*;
/** Separate local work estimate; never changes a real price, authorization, duration or payment. */
final class RepairExtrasDemo{
 static final int PENDING=0,APPROVED=1,DECLINED=2,WITHDRAWN=3,DONE=4;
 static final int MAX=24,PER_JOB=6,MAX_PRICE=10000000,MAX_MINUTES=720;
 static final class Entry{
  final String repair,title;final int number,price,minutes,state;
  Entry(String repair,int number,String title,int price,int minutes,int state){this.repair=repair;this.number=number;this.title=title;this.price=price;this.minutes=minutes;this.state=state;}
  String id(){return repair+"-X"+number;}
  JSONArray json(){return new JSONArray().put(repair).put(number).put(title).put(price).put(minutes).put(state);}
 }
 private final ArrayList<Entry> rows=new ArrayList<>();
 private MasterExchangeDemo master;private DemoChronology history;
 void link(MasterExchangeDemo m,DemoChronology h){master=m;history=h;}
 private boolean room(){return master!=null&&history!=null&&history.room();}
 List<Entry> entries(){return Collections.unmodifiableList(new ArrayList<>(rows));}
 List<Entry> forRepair(String id){ArrayList<Entry> out=new ArrayList<>();for(Entry e:rows)if(e.repair.equals(id))out.add(e);return out;}
 Entry find(String id){for(Entry e:rows)if(e.id().equals(id))return e;return null;}
 int count(String id){return forRepair(id).size();}
 long agreed(String id){long sum=0;for(Entry e:forRepair(id))if(e.state==APPROVED||e.state==DONE)sum+=e.price;return sum;}
 long pending(String id){long sum=0;for(Entry e:forRepair(id))if(e.state==PENDING)sum+=e.price;return sum;}
 boolean resolved(String id){for(Entry e:forRepair(id))if(e.state==PENDING||e.state==APPROVED)return false;return true;}
 boolean canPropose(String repair){return room()&&rows.size()<MAX&&count(repair)<PER_JOB&&master.extraEligible(repair,false);}
 private static boolean valid(Entry e){return e!=null&&RepairPartsDemo.repairNumber(e.repair)>0&&e.number>=1&&e.number<=PER_JOB&&e.title!=null&&!e.title.isEmpty()&&e.title.equals(e.title.trim())&&e.title.length()<=100&&!e.title.matches("(?s).*[\\p{Cc}\\p{Cf}].*")&&e.price>=1&&e.price<=MAX_PRICE&&e.minutes>=15&&e.minutes<=MAX_MINUTES&&e.minutes%15==0&&e.state>=PENDING&&e.state<=DONE;}
 boolean propose(int role,String repair,String title,int price,int minutes){
  if(role!=RoleWorkspacePreview.MASTER||!canPropose(repair)||title==null)return false;
  Entry next=new Entry(repair,count(repair)+1,title.trim(),price,minutes,PENDING);if(!valid(next))return false;
  for(Entry old:forRepair(repair))if((old.state==PENDING||old.state==APPROVED||old.state==DONE)&&old.title.equalsIgnoreCase(next.title))return false;
  rows.add(next);history.extra(DemoChronology.Kind.EXTRA_OFFER,null,next);return true;
 }
 boolean decide(int role,String id,boolean agree){
  Entry e=find(id);if(role!=RoleWorkspacePreview.CLIENT||!room()||e==null||e.state!=PENDING||agree&&!master.extraEligible(e.repair,false))return false;
  return change(e,agree?APPROVED:DECLINED,agree?DemoChronology.Kind.EXTRA_AGREE:DemoChronology.Kind.EXTRA_REFUSE);
 }
 boolean withdraw(int role,String id){Entry e=find(id);return role==RoleWorkspacePreview.MASTER&&room()&&e!=null&&e.state==PENDING&&change(e,WITHDRAWN,DemoChronology.Kind.EXTRA_WITHDRAW);}
 boolean complete(int role,String id){Entry e=find(id);return role==RoleWorkspacePreview.MASTER&&room()&&e!=null&&e.state==APPROVED&&master.extraEligible(e.repair,true)&&change(e,DONE,DemoChronology.Kind.EXTRA_DONE);}
 private boolean change(Entry e,int target,DemoChronology.Kind kind){int i=rows.indexOf(e);if(i<0)return false;Entry n=new Entry(e.repair,e.number,e.title,e.price,e.minutes,target);rows.set(i,n);history.extra(kind,e,n);return true;}
 JSONArray encode(){JSONArray a=new JSONArray();for(Entry e:rows)a.put(e.json());return a;}
 private static int n(JSONArray a,int i)throws JSONException{Object v=a.get(i);if(!(v instanceof Integer))throw new JSONException("int");return (Integer)v;}
 static RepairExtrasDemo read(JSONArray a){if(a==null||a.length()>MAX)return null;RepairExtrasDemo d=new RepairExtrasDemo();try{for(int i=0;i<a.length();i++){JSONArray r=a.getJSONArray(i);if(r.length()!=6||!(r.get(0) instanceof String)||!(r.get(2) instanceof String))return null;Entry e=new Entry(r.getString(0),n(r,1),r.getString(2),n(r,3),n(r,4),n(r,5));if(!valid(e)||e.number!=d.count(e.repair)+1)return null;for(Entry old:d.forRepair(e.repair))if((old.state==PENDING||old.state==APPROVED||old.state==DONE)&&old.title.equalsIgnoreCase(e.title))return null;d.rows.add(e);}return d;}catch(Exception invalid){return null;}}
 static String status(int s){switch(s){case APPROVED:return "Согласовано клиентом";case DECLINED:return "Отклонено";case WITHDRAWN:return "Отозвано";case DONE:return "Выполнено";default:return "Ожидает согласия";}}
}
