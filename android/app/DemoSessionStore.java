package org.microcore.genesis.lab;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.Objects;
/** One local process. The state and completion receipts are checked and committed together. */
final class DemoSessionStore {
 private final SharedPreferences prefs;
 private final java.util.function.Supplier<String> anchorAuthority;
 static final String PREFS="shared_demo_session_v1";
 static final String RECEIPTS="receipts";
 static final String STATE="state";
 static final String GENERATION="demo_generation",BACKUP="demo_backup",QUARANTINE="demo_quarantine";
 static final Object LOCK=new Object();
 // Android may update its memory cache even when the disk commit reports failure.
 // Never present that uncertain state as successfully persisted until the process restarts.
 private static boolean uncertain;
 private String baseline,baselineGeneration,baselineAnchor;
 private boolean invalid=true;
 DemoSessionStore(Context c){this(c.getSharedPreferences(PREFS,Context.MODE_PRIVATE),()->DemoCalendarAnchorStore.read(c));}
 DemoSessionStore(SharedPreferences prefs){this(prefs,null);}
 DemoSessionStore(SharedPreferences prefs,java.util.function.Supplier<String> authority){this.prefs=Objects.requireNonNull(prefs);this.anchorAuthority=authority;}
 private boolean validAnchor(String anchor){
  if(!DemoSessionArchive.anchorValid(anchor))return false;
  try{return anchorAuthority==null||anchor.equals(anchorAuthority.get());}catch(RuntimeException unavailable){return false;}
 }
 private boolean matchesAnchor(String anchor){return Objects.equals(baselineAnchor,anchor)&&validAnchor(anchor);}

 DemoSessionState open(String anchor){synchronized(LOCK){
  if(uncertain||!validAnchor(anchor)){invalid=true;return null;}
  baselineAnchor=anchor;
  try{baselineGeneration=generation(prefs);if(baselineGeneration==null){invalid=true;return null;}baseline=prefs.getString(STATE,null);DemoSessionState s=DemoSessionState.readPair(baseline,prefs.getString(RECEIPTS,null),anchor);invalid=s==null;return s;}
  catch(ClassCastException e){invalid=true;return null;}
 }}
 static final class Snapshot {
  final DemoSessionState state;final String raw;
  Snapshot(DemoSessionState state,String raw){this.state=state;this.raw=raw;}
 }
 Snapshot readSnapshot(String anchor){synchronized(LOCK){
  DemoSessionState state=open(anchor);return state==null?null:new Snapshot(state,baseline);
 }}
 boolean saveFrom(String expected,String raw,String anchor){synchronized(LOCK){return Objects.equals(baseline,expected)&&save(raw,anchor);}}
 boolean save(String raw,String anchor){return saveChecked(raw,anchor,false,null);}
 interface ScopeRead { MasterOfferCatalogScope read() throws Exception; }
 boolean saveMasterSettingsFrom(String expected,String raw,String anchor){return saveMasterSettingsFrom(expected,raw,anchor,null);}
 boolean saveMasterSettingsFrom(String expected,String raw,String anchor,ScopeRead authority){synchronized(LOCK){return Objects.equals(baseline,expected)&&saveChecked(raw,anchor,true,authority);}}
 private boolean saveChecked(String raw,String anchor,boolean settingsEdit,ScopeRead authority){synchronized(LOCK){
  if(invalid||uncertain||!matchesAnchor(anchor))return false;
  try{
   if(!Objects.equals(baselineGeneration,generation(prefs))||!Objects.equals(baseline,prefs.getString(STATE,null)))return false;
   String receipts=prefs.getString(RECEIPTS,null);
   DemoSessionState a=DemoSessionState.readPair(baseline,receipts,anchor),b=DemoSessionState.readPair(raw,receipts,anchor);if(!chronologyExtension(a,b,false))return false;
   if(settingsEdit){
    MasterSettings next=b.master.settings;
    if(!next.consistent(b.master))return false;
    b.master.settings=a.master.settings;
    boolean only=DemoSessionState.encode(anchor,a.master,a.parts,a.linked).equals(DemoSessionState.encode(anchor,b.master,b.parts,b.linked));
    b.master.settings=next;if(!only)return false;
    // No generation or owner rebinding of retained IDs. Fresh verified read is
    // mandatory for additions and price/duration changes; UI must call on worker.
    MasterOfferCatalogScope fresh=null;
    if(next.needsVerifiedScopeFrom(a.master.settings)){
     if(authority==null)return false;try{fresh=authority.read();}catch(Exception unavailable){return false;}
    }
    if(!next.canCommitOffersFrom(a.master.settings,fresh))return false;
   }else if(!a.master.settings.same(b.master.settings))return false;
   if(Objects.equals(baseline,raw))return true;
   if(!checkedCommit(prefs.edit().putString(STATE,raw)))return false;
   baseline=raw;return true;
  }catch(ClassCastException e){return false;}
 }}
 private static boolean chronologyExtension(DemoSessionState a,DemoSessionState b,boolean receipt){
  if(a==null||b==null||!a.chronology.prefixOf(b.chronology))return false;
  boolean business=!java.util.Arrays.equals(a.master.snapshot(),b.master.snapshot())||!java.util.Arrays.equals(a.master.draftSnapshot(),b.master.draftSnapshot())||!java.util.Arrays.equals(a.parts.snapshot(),b.parts.snapshot())||!a.extras.encode().toString().equals(b.extras.encode().toString());
  int n=b.chronology.size()-a.chronology.size();
  if(business&&n==0)return false;
  if(receipt){java.util.List<DemoChronology.Event> events=b.chronology.visible(RoleWorkspacePreview.CLIENT,null);return n==1&&events.get(events.size()-1).kind==DemoChronology.Kind.RECEIPT;}
  for(DemoChronology.Event e:b.chronology.visible(RoleWorkspacePreview.CLIENT,null))if(e.seq>a.chronology.size()&&e.kind==DemoChronology.Kind.RECEIPT)return false;
  return true;
 }
 private static boolean same(CommunityCompletedDemo.Entry a,CommunityCompletedDemo.Entry b){
  return a!=null&&b!=null&&a.id.equals(b.id)&&a.work.equals(b.work)&&a.car.equals(b.car)&&a.story==b.story&&a.liked==b.liked&&a.stars==b.stars&&a.review.equals(b.review);
 }
 private static boolean oneNewReceipt(String oldRaw,String newRaw){
  CommunityCompletedDemo a=CommunityCompletedDemo.read(oldRaw),b=CommunityCompletedDemo.read(newRaw);
  if(a==null||b==null||b.entries().size()!=a.entries().size()+1)return false;
  for(CommunityCompletedDemo.Entry e:a.entries())if(!same(e,b.get(e.id)))return false;
  for(CommunityCompletedDemo.Entry e:b.entries())if(a.get(e.id)==null&&(e.story||e.liked||e.stars!=0||!e.review.isEmpty()))return false;
  return true;
 }
 boolean commitReceiptFrom(String expected,String raw,String anchor,String oldReceipts,String newReceipts){synchronized(LOCK){return Objects.equals(baseline,expected)&&commitReceipt(raw,anchor,oldReceipts,newReceipts);}}
 boolean commitReceipt(String raw,String anchor,String oldReceipts,String newReceipts){synchronized(LOCK){
  if(invalid||uncertain||!matchesAnchor(anchor))return false;
  try{
   if(!Objects.equals(baselineGeneration,generation(prefs))||!Objects.equals(baseline,prefs.getString(STATE,null))||!Objects.equals(oldReceipts,prefs.getString(RECEIPTS,null)))return false;
   DemoSessionState before=DemoSessionState.readPair(baseline,oldReceipts,anchor),after=DemoSessionState.readPair(raw,newReceipts,anchor);
   if(!chronologyExtension(before,after,true)||!before.master.settings.same(after.master.settings)||!oneNewReceipt(oldReceipts,newReceipts))return false;
   if(!checkedCommit(prefs.edit().putString(STATE,raw).putString(RECEIPTS,newReceipts)))return false;
   baseline=raw;return true;
  }catch(ClassCastException e){return false;}
 }}
 boolean current(){synchronized(LOCK){try{return !uncertain&&!invalid&&matchesAnchor(baselineAnchor)&&Objects.equals(baselineGeneration,generation(prefs))&&Objects.equals(baseline,prefs.getString(STATE,null));}catch(ClassCastException e){return false;}}}
 static boolean checkedCommit(SharedPreferences.Editor editor){synchronized(LOCK){if(uncertain)return false;try{if(!editor.commit()){uncertain=true;return false;}return true;}catch(RuntimeException io){uncertain=true;return false;}}}
 static CommunityCompletedDemo readReceipts(SharedPreferences p,String anchor){synchronized(LOCK){
  if(uncertain||!DemoSessionArchive.anchorValid(anchor)||generation(p)==null)return null;
  try{
   String state=p.getString(STATE,null),receipts=p.getString(RECEIPTS,null);
   return DemoSessionState.readPair(state,receipts,anchor)==null?null:CommunityCompletedDemo.read(receipts);
  }catch(ClassCastException e){return null;}
 }}

 static String generation(SharedPreferences p){synchronized(LOCK){
  if(uncertain)return null;
  try{String value=p.getString(GENERATION,"0");if(value==null||!value.matches("0|[1-9][0-9]{0,18}"))return null;long n=Long.parseLong(value);return n>=0?value:null;}catch(RuntimeException e){return null;}
 }}
 static final class Plan{
  final String anchor,generation,state,receipts,backup,quarantine;final boolean valid,backupValid,quarantineValid;
  Plan(String a,String g,String s,String r,String b,String q){anchor=a;generation=g;state=s;receipts=r;backup=b;quarantine=q;valid=DemoSessionState.readPair(s,r,a)!=null;backupValid=DemoSessionArchive.read(b,a,false)!=null;quarantineValid=DemoSessionArchive.read(q,a,true)!=null;}
  String exportCurrent(){return valid?DemoSessionArchive.encode(anchor,state,receipts,false):null;}
 }
 Plan maintenance(String anchor){synchronized(LOCK){
  String g=generation(prefs);if(g==null||!matchesAnchor(anchor))return null;
  try{String s=prefs.getString(STATE,null),r=prefs.getString(RECEIPTS,null),b=prefs.getString(BACKUP,null),q=prefs.getString(QUARANTINE,null);
   if(!DemoSessionArchive.bounded(s,r)||(b!=null&&b.length()>DemoSessionArchive.MAX)||(q!=null&&q.length()>DemoSessionArchive.MAX))return null;
   return new Plan(anchor,g,s,r,b,q);
  }catch(ClassCastException e){return null;}
 }}
 private boolean still(Plan plan){
  if(plan==null||uncertain||!matchesAnchor(plan.anchor)||!Objects.equals(plan.generation,generation(prefs)))return false;
  try{return Objects.equals(plan.state,prefs.getString(STATE,null))&&Objects.equals(plan.receipts,prefs.getString(RECEIPTS,null))&&Objects.equals(plan.backup,prefs.getString(BACKUP,null))&&Objects.equals(plan.quarantine,prefs.getString(QUARANTINE,null));}
  catch(ClassCastException e){return false;}
 }
 /** Exact read-only freshness check for the visible maintenance interaction. */
 boolean maintenanceCurrent(Plan plan){synchronized(LOCK){return still(plan);}}
 /** Read only an unchanged, explicitly selected archive from the exact maintenance plan. */
 String exportArchive(Plan plan,DemoExportGate.Kind kind){synchronized(LOCK){
  if(kind==null||!still(plan))return null;
  String raw;
  switch(kind){
   case CURRENT:raw=plan.exportCurrent();break;
   case BACKUP:raw=plan.backupValid?plan.backup:null;break;
   case QUARANTINE:raw=plan.quarantineValid?plan.quarantine:null;break;
   default:return null;
  }
  return DemoSessionArchive.read(raw,plan.anchor,kind.quarantine)==null?null:raw;
 }}
 private String next(Plan plan){try{long n=Long.parseLong(plan.generation);return n==Long.MAX_VALUE?null:Long.toString(n+1);}catch(RuntimeException e){return null;}}
 boolean reset(Plan plan){synchronized(LOCK){
  if(!still(plan)||!plan.valid||plan.backup!=null&&!plan.backupValid)return false;
  String archive=plan.exportCurrent(),g=next(plan);if(archive==null||g==null)return false;
  DemoSessionState fresh=DemoSessionState.empty();String s=DemoSessionState.encode(plan.anchor,fresh.master,fresh.parts,fresh.linked),r=new CommunityCompletedDemo().encode();
  if(DemoSessionState.readPair(s,r,plan.anchor)==null)return false;
  if(!checkedCommit(prefs.edit().putString(BACKUP,archive).putString(STATE,s).putString(RECEIPTS,r).putString(GENERATION,g)))return false;
  baseline=s;baselineGeneration=g;invalid=false;return true;
 }}
 boolean restore(Plan plan){synchronized(LOCK){
  if(!still(plan)||!plan.backupValid)return false;
  DemoSessionArchive prior=DemoSessionArchive.read(plan.backup,plan.anchor,false);String g=next(plan);if(prior==null||g==null)return false;
  SharedPreferences.Editor ed=prefs.edit();
  if(plan.valid){String previous=plan.exportCurrent();if(previous==null)return false;ed.putString(BACKUP,previous);}
  else {
   // Preserve exact damaged strings first. Never overwrite another quarantined pair.
   if(plan.quarantine!=null)return false;
   String quarantine=DemoSessionArchive.encode(plan.anchor,plan.state,plan.receipts,true);if(quarantine==null)return false;
   ed.putString(QUARANTINE,quarantine);
  }
  String s=prior.state,r=prior.receipts;
  if(s==null){DemoSessionState fresh=DemoSessionState.empty();s=DemoSessionState.encode(plan.anchor,fresh.master,fresh.parts,fresh.linked);}
  if(r==null)r=new CommunityCompletedDemo().encode();
  if(DemoSessionState.readPair(s,r,plan.anchor)==null)return false;
  if(!checkedCommit(ed.putString(STATE,s).putString(RECEIPTS,r).putString(GENERATION,g)))return false;
  baseline=s;baselineGeneration=g;invalid=false;return true;
 }}
}
