package org.microcore.genesis.lab;
import java.util.Arrays;
import org.json.*;
/** Bounded, local-only versioned state shared by the four educational cabinets. */
final class DemoSessionState {
 static final int MAX_BYTES=131072;
 final MasterExchangeDemo master;
 final RepairPartsDemo parts;
 final LinkedRolePreviewState linked;
 final DemoChronology chronology;final RepairExtrasDemo extras;
 private DemoSessionState(MasterExchangeDemo m,RepairPartsDemo p,LinkedRolePreviewState l,DemoChronology h,RepairExtrasDemo e){master=m;parts=p;linked=l;chronology=h;extras=e;m.linkTimeline(h);p.linkTimeline(h);m.linkExtras(e);e.link(m,h);}
 static DemoSessionState empty(){return new DemoSessionState(new MasterExchangeDemo(),new RepairPartsDemo(),new LinkedRolePreviewState(),new DemoChronology(),new RepairExtrasDemo());}
 private static JSONArray ints(int[] in){JSONArray a=new JSONArray();for(int v:in)a.put(v);return a;}
 private static Object strings(String[] in){if(in==null)return JSONObject.NULL;JSONArray a=new JSONArray();for(String s:in)a.put(s==null?JSONObject.NULL:s);return a;}
 private static String[] normalizedNotes(String[] notes){String[] out=notes.clone();for(int i=0;i<out.length;i++)if("".equals(out[i]))out[i]=null;return out;}
 static String encode(String anchor,MasterExchangeDemo master,RepairPartsDemo parts,LinkedRolePreviewState linked){
  try{DemoChronology h=master.timeline();if(h!=parts.timeline())throw new IllegalStateException("unlinked history");JSONObject out=new JSONObject().put("version",master.settings.emptyState()?(PartReturnHistory.hasReturns(parts)?8:7):9).put("anchor",anchor).put("master",ints(master.snapshot())).put("draft",strings(master.draftSnapshot())).put("notes",strings(normalizedNotes(master.notesSnapshot()))).put("parts",ints(parts.snapshot())).put("linked",ints(linked.snapshot())).put("history",h==null?new JSONArray():h.encode()).put("extras",master.extras()==null?new JSONArray():master.extras().encode());if(!master.settings.emptyState())out.put("master_settings",master.settings.encode());return out.toString();}
  catch(JSONException e){throw new IllegalStateException("demo encode",e);}
 }
 private static int[] intArray(JSONArray a,int max)throws JSONException{
  if(a.length()>max)throw new JSONException("too many values");int[] out=new int[a.length()];
  for(int i=0;i<out.length;i++){Object v=a.get(i);if(!(v instanceof Integer))throw new JSONException("not integer");out[i]=(Integer)v;}return out;
 }
 private static String[] stringArray(Object value,int count,int max,boolean nullable)throws JSONException{
  if(value==JSONObject.NULL&&nullable)return null;if(!(value instanceof JSONArray))throw new JSONException("not array");JSONArray a=(JSONArray)value;
  if(a.length()!=count)throw new JSONException("length");String[] out=new String[count];for(int i=0;i<count;i++){Object v=a.get(i);if(v==JSONObject.NULL)out[i]=null;else if(v instanceof String&&((String)v).length()<=max)out[i]=(String)v;else throw new JSONException("not string");}return out;
 }
 static DemoSessionState read(String raw,String anchor){
  if(raw==null)return empty();if(raw.length()>MAX_BYTES||anchor==null)return null;
  try{
   JSONObject o=new JSONObject(raw);
   if(!(o.get("version") instanceof Integer)||!anchor.equals(o.get("anchor")))return null;int version=o.getInt("version");if(version<1||version>9||o.length()!=(version==1?7:version<5?8:version==9?10:9))return null;DemoChronology h=version==1?new DemoChronology():DemoChronology.read(o.getJSONArray("history"));if(h==null)return null;RepairExtrasDemo extraData=version<5?new RepairExtrasDemo():RepairExtrasDemo.read(o.getJSONArray("extras"));if(extraData==null)return null;
   int[] m=intArray(o.getJSONArray("master"),256),p=intArray(o.getJSONArray("parts"),RepairPartsDemo.MAX_RECORDS*RepairPartsDemo.WIDTH),l=intArray(o.getJSONArray("linked"),3);
   if(version<3){p=RepairPartsDemo.legacy(p);if(p==null)return null;}if(version<7){m=MasterExchangeDemo.legacySnapshot(m);if(m==null)return null;}
   String[] d=stringArray(o.get("draft"),4,120,true),n=stringArray(o.get("notes"),version<7?MasterExchangeDemo.LEGACY_REQUESTS:MasterExchangeDemo.REQUESTS.length,160,false);if(version<7)n=java.util.Arrays.copyOf(n,MasterExchangeDemo.REQUESTS.length);
   MasterExchangeDemo master=new MasterExchangeDemo(m,d);master.restoreNotes(n);RepairPartsDemo parts=new RepairPartsDemo(p);LinkedRolePreviewState linked=new LinkedRolePreviewState(l);
   if(!Arrays.equals(m,master.snapshot())||!Arrays.equals(d,master.draftSnapshot())||!Arrays.equals(normalizedNotes(n),normalizedNotes(master.notesSnapshot()))||!Arrays.equals(p,parts.snapshot())||!Arrays.equals(l,linked.snapshot()))return null;
   for(RepairPartsDemo.Entry e:parts.entries()){
    int job=e.repair;
    if(job>=1&&master.deferred(e.repairId())==null&&(master.held(e.repairId())==null||master.job(e.repairId(),master.held(e.repairId()).day,0)==null))return null;
   }
   if(!PartReturnHistory.valid(master,parts,h,version))return null;
   if(!master.fixedConsistent())return null;
   if(version==9){MasterSettings settings=MasterSettings.decode(o.getJSONObject("master_settings"));if(settings==null||settings.emptyState()||!settings.consistent(master))return null;master.settings=settings;}
   for(RepairExtrasDemo.Entry work:extraData.entries()){MasterExchangeDemo.Job job=master.extraJob(work.repair);if(job==null&&master.deferred(work.repair)==null)return null;if(job!=null&&(job.phase==MasterExchangeDemo.READY||job.phase==MasterExchangeDemo.CLOSED)&&!extraData.resolved(work.repair))return null;}
   return new DemoSessionState(master,parts,linked,h,extraData);
  }catch(Exception invalid){return null;}
 }
 /** Every local receipt must refer to one actually closed job with resolved details; initial DEMO-00 is history only. */
 static boolean receiptsMatch(DemoSessionState s,CommunityCompletedDemo receipts){
  if(s==null||receipts==null)return false;
  java.util.Set<Integer> days=new java.util.TreeSet<>();
  for(int i=0;i<MasterDemoSchedule.DAYS;i++)days.add(i);
  for(MasterExchangeDemo.Request r:MasterExchangeDemo.REQUESTS){MasterExchangeDemo.Slot slot=s.master.held(r.id);if(slot!=null)days.add(slot.day);}
  java.util.Set<String> closed=new java.util.HashSet<>();
  for(int day:days)for(MasterExchangeDemo.Job job:s.master.jobs(day,0))if(job.phase==MasterExchangeDemo.CLOSED){
   if(!closed.add(job.id)||!s.parts.resolved(job.id)||!s.extras.resolved(job.id))return false;
   CommunityCompletedDemo.Entry e=receipts.get(job.id);
   if(e==null||!e.work.equals(job.work)||!e.car.equals(job.car))return false;
  }
  return closed.size()==receipts.entries().size();
 }
 static DemoSessionState readPair(String raw,String receiptRaw,String anchor){
  DemoSessionState state=read(raw,anchor);
  return receiptsMatch(state,CommunityCompletedDemo.read(receiptRaw))?state:null;
 }

}
