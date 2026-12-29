package org.microcore.genesis.lab;
import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.util.*;
/** JVM test of the real store logic against an in-memory SharedPreferences contract double.
    Not evidence of Android's disk or UI behavior. */
final class DemoSessionStoreTest {
 static final String A="2026-12-29",S=DemoSessionStore.STATE,R=DemoSessionStore.RECEIPTS;
 static int checks;
 static void must(boolean v){checks++;if(!v)throw new AssertionError("check "+checks);}
 static String raw(DemoSessionState x){return DemoSessionState.encode(A,x.master,x.parts,x.linked);}
 static final class Fake{
  final Map<String,Object> values=new HashMap<>();int commits;boolean failAfterMemory;
  SharedPreferences prefs=(SharedPreferences)Proxy.newProxyInstance(SharedPreferences.class.getClassLoader(),new Class[]{SharedPreferences.class},(proxy,method,args)->{
    if(method.getName().equals("getString")){Object x=values.getOrDefault(args[0],args[1]);if(x!=null&&!(x instanceof String))throw new ClassCastException();return x;}
    if(method.getName().equals("edit")){Map<String,Object> pending=new HashMap<>();return Proxy.newProxyInstance(SharedPreferences.Editor.class.getClassLoader(),new Class[]{SharedPreferences.Editor.class},(ed,m,a)->{
      if(m.getName().equals("putString")){pending.put((String)a[0],a[1]);return ed;}
      if(m.getName().equals("commit")){commits++;values.putAll(pending);return !failAfterMemory;}
      throw new UnsupportedOperationException(m.getName());
    });}
    throw new UnsupportedOperationException(method.getName());
  });
 }
 public static void main(String[] args){
  Fake f=new Fake();DemoSessionStore one=new DemoSessionStore(f.prefs),two=new DemoSessionStore(f.prefs);
  DemoSessionState first=one.open(A),stale=two.open(A);must(first!=null&&stale!=null);must(one.save(raw(first),A));must(!two.save(raw(stale),A));must(!two.current());must(two.open(A)!=null);must(two.current());
  must(first.master.transition("DEMO-01",0,MasterExchangeDemo.READY,0));must(one.save(raw(first),A));must(!two.current());
  DemoSessionState closed=DemoSessionState.read(raw(first),A);MasterExchangeDemo.Job j=closed.master.job("DEMO-01",0,0);
  must(closed.master.confirmReceipt(RoleWorkspacePreview.CLIENT,j.id,0,true));
  CommunityCompletedDemo c=new CommunityCompletedDemo();must(c.completion(RoleWorkspacePreview.CLIENT,j.id,j.work,j.car,true));
  int before=f.commits;must(!one.save(raw(closed),A));must(f.commits==before); // state-only close denied
  must(!one.commitReceipt(raw(first),A,null,c.encode()));must(f.commits==before); // receipt-only denied
  CommunityCompletedDemo wrong=new CommunityCompletedDemo();must(wrong.completion(RoleWorkspacePreview.CLIENT,j.id,"wrong",j.car,true));
  must(!one.commitReceipt(raw(closed),A,null,wrong.encode()));must(f.commits==before);
  must(one.commitReceipt(raw(closed),A,null,c.encode()));must(f.commits==before+1);
  must(f.values.get(S).equals(raw(closed))&&f.values.get(R).equals(c.encode()));
  must(DemoSessionStore.readReceipts(f.prefs,A).get(j.id)!=null);
  must(!one.commitReceipt(raw(closed),A,c.encode(),c.encode())); // duplicate receipt
  DemoSessionState reopened=new DemoSessionStore(f.prefs).open(A);must(reopened!=null&&reopened.master.job(j.id,0,0).phase==MasterExchangeDemo.CLOSED);
  must(c.story(RoleWorkspacePreview.CLIENT,j.id));must(c.review(RoleWorkspacePreview.CLIENT,j.id,1,"Учебная оценка"));
  f.values.put(R,c.encode());must(DemoSessionStore.readReceipts(f.prefs,A).get(j.id).stars==1);must(one.save(raw(reopened),A)); // unrelated story update must not make session stale
  // Simulate a corrupted pair: independently valid receipt detached from state.
  f.values.put(S,raw(first));must(new DemoSessionStore(f.prefs).open(A)==null);must(DemoSessionStore.readReceipts(f.prefs,A)==null);
  f.values.put(S,raw(closed));f.values.remove(R);must(new DemoSessionStore(f.prefs).open(A)==null);must(DemoSessionStore.readReceipts(f.prefs,A)==null);
  f.values.put(R,c.encode());must(new DemoSessionStore(f.prefs).open("2026-12-30")==null);
  f.values.put(R,42);must(new DemoSessionStore(f.prefs).open(A)==null);f.values.put(R,c.encode());
  DemoSessionStore failed=new DemoSessionStore(f.prefs);DemoSessionState current=failed.open(A);must(current!=null);
  current.linked.chooseScenario(LinkedRolePreviewState.APPROVED);f.failAfterMemory=true;must(!failed.save(raw(current),A));must(!failed.current());must(f.values.get(S).equals(raw(current))); // fake simulates Android commit false after memory change
  must(new DemoSessionStore(f.prefs).open(A)==null);must(DemoSessionStore.readReceipts(f.prefs,A)==null);
  f.failAfterMemory=false;must(!failed.save(raw(current),A)); // uncertain process not permitted to resume writes
  System.out.println("PASS "+checks+" real store pair/stale/one-commit/invalid/failure-contract checks (fake SharedPreferences, not Android runtime)");
 }
}
