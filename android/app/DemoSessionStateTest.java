package org.microcore.genesis.lab;
import java.util.Arrays;
import org.json.*;
final class DemoSessionStateTest {
 static final String ANCHOR="2026-12-29";
 static int checks=0;
 static void must(boolean b){checks++;if(!b)throw new AssertionError("check "+checks);}
 static DemoSessionState reopen(DemoSessionState s){String raw=DemoSessionState.encode(ANCHOR,s.master,s.parts,s.linked);DemoSessionState r=DemoSessionState.read(raw,ANCHOR);must(r!=null);must(Arrays.equals(s.master.snapshot(),r.master.snapshot()));must(Arrays.equals(s.parts.snapshot(),r.parts.snapshot()));must(Arrays.equals(s.linked.snapshot(),r.linked.snapshot()));return r;}
 static void invalid(JSONObject o)throws JSONException{must(DemoSessionState.read(o.toString(),ANCHOR)==null);}
 public static void main(String[] args)throws Exception{
  DemoSessionState s=DemoSessionState.read(null,ANCHOR);must(s!=null);s=reopen(s);
  must(s.master.createDraft("Проверка двигателя","Учебная машина",4,600));s=reopen(s);
  must(s.master.offer("DEMO-12",new MasterExchangeDemo.Slot(4,600,120,2,18000),"Учебная цена"));
  s=reopen(s);must(s.master.note("DEMO-12").equals("Учебная цена"));must(s.master.clientDecision("DEMO-12",true));s=reopen(s);must(s.master.held("DEMO-12").price==18000);
  must(s.parts.request(RoleWorkspacePreview.MASTER,"DEMO-12",0,2,true));s=reopen(s);String id="DEMO-12-P1";
  must(s.parts.quote(RoleWorkspacePreview.SHOP,id,3500));s=reopen(s);must(s.parts.decide(RoleWorkspacePreview.CLIENT,id,true));s=reopen(s);must(s.parts.reserve(RoleWorkspacePreview.SHOP,id));s=reopen(s);must(s.parts.available(0)==4);
  must(s.parts.pack(RoleWorkspacePreview.SHOP,id));s=reopen(s);must(s.parts.issue(RoleWorkspacePreview.SHOP,id));s=reopen(s);must(s.parts.receive(RoleWorkspacePreview.MASTER,id));s=reopen(s);
  must(s.master.transition("DEMO-12",4,MasterExchangeDemo.WORKING,0));s=reopen(s);must(s.master.transition("DEMO-12",4,MasterExchangeDemo.READY,0));s=reopen(s);
  must(s.master.confirmReceipt(RoleWorkspacePreview.CLIENT,"DEMO-12",4,s.parts.resolved("DEMO-12")));s.linked.chooseScenario(LinkedRolePreviewState.APPROVED);s=reopen(s);must(s.master.job("DEMO-12",4,0).phase==MasterExchangeDemo.CLOSED);must(s.parts.issued(0)==2);
  String raw=DemoSessionState.encode(ANCHOR,s.master,s.parts,s.linked);
  must(DemoSessionState.read(raw,"2026-12-30")==null);must(DemoSessionState.read("bad",ANCHOR)==null);must(DemoSessionState.read(new String(new char[32769]).replace('\0','x'),ANCHOR)==null);
  invalid(new JSONObject(raw).put("version",8));invalid(new JSONObject(raw).put("other",1));invalid(new JSONObject(raw).put("draft",JSONObject.NULL));invalid(new JSONObject(raw).put("master",new JSONArray()));invalid(new JSONObject(raw).put("linked",new JSONArray().put(999).put(0).put(0)));
  JSONObject altered=new JSONObject(raw);altered.getJSONArray("parts").put(2,999);invalid(altered);
  altered=new JSONObject(raw);altered.getJSONArray("notes").put(0,"foreign");invalid(altered);
  altered=new JSONObject(raw);altered.getJSONArray("master").put(0,"0");invalid(altered);
  System.out.println("PASS "+checks+" shared demo persistence checks; actual model reopen at each role transition, invalid/mismatched data rejected");
 }
}
