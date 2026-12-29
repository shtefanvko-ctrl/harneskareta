package org.microcore.genesis.lab;
import java.util.*;
import org.json.*;

final class MasterPublicSettingsTest {
 static int checks;
 static void need(boolean ok){checks++;if(!ok)throw new AssertionError("check "+checks);}
 static String enc(DemoSessionState s){return DemoSessionStateStoreCodec.encode(s);}
 static final class DemoSessionStateStoreCodec{
  static String encode(DemoSessionState x){return DemoSessionState.encode(DemoSessionStoreTest.A,x.master,x.parts,x.linked);}
 }
 static MasterOfferCatalogScope scope(String key)throws Exception{return MasterOfferCatalogScope.fromVerifiedRead(new CatalogSeedReader.Read(MasterOfferCatalogScopeTest.synthetic(),"fixture",key));}
 static MasterSettings.Offer o(String id,String cat,int price){return new MasterSettings.Offer(id,cat,price,60);}
 public static void main(String[] args)throws Exception{
  MasterOfferCatalogScope a=scope(MasterOfferCatalogScopeTest.ARCHIVE),b=scope(MasterOfferCatalogScopeTest.SIGNED);
  MasterSettings empty=MasterSettings.empty();
  MasterSettings base=empty.select("mechanic",true).select("diagnost",true);
  need(base.identity().isEmpty()); need(base.categories(a,MasterSettings.profession("mechanic")).size()==2);
  need(base.setOffer(o("123","engine",8000),true,null)==null);
  need(base.setOffer(o("123","diagnostics",8000),true,a)==null);
  need(base.setOffer(o("123","engine",0),true,a)==null);
  MasterSettings first=base.setOffer(o("123","engine",8000),true,a);
  need(first!=null&&first.identity().equals(a.identity())&&first.verifiedCatalog(a));
  need(!first.verifiedCatalog(b)&&!first.verifiedCatalog(null));
  need(first.setOffer(o("123","engine",9000),true,b)==null);
  need(first.setOffer(o("service-2","diagnostics",9000),true,b)==null);
  MasterSettings both=first.setOffer(o("service-2","diagnostics",9000),true,a);
  need(both!=null&&both.verifiedCatalog(a)&&both.needsVerifiedScopeFrom(first));
  need(both.canCommitOffersFrom(first,a)&&!both.canCommitOffersFrom(first,b));
  need(both.same(MasterSettings.decode(both.encode())));
  MasterSettings cleared=both.clearOffers();need(cleared.identity().isEmpty()&&cleared.selected("mechanic")&&cleared.selected("diagnost")&&cleared.canCommitOffersFrom(both,null));
  need(both.select("mechanic",false).offer("123")!=null); // overlap via diagnost
  need(both.select("mechanic",false).select("diagnost",false).identity().isEmpty());
  need(first.setOffer(o("123","diagnostics",8000),false,null)==null);
  MasterSettings removed=first.setOffer(o("123","engine",1),false,null);
  need(removed.identity().isEmpty()&&removed.canCommitOffersFrom(first,null));
  MasterSettings rebound=removed.setOffer(o("123","engine",8000),true,b);
  need(rebound!=null&&rebound.canCommitOffersFrom(removed,b)&&!rebound.canCommitOffersFrom(first,b));
  JSONObject legacy=first.encode().put("schema",1).put("catalog","owner-services:"+MasterOfferCatalogScopeTest.repeat("a",64));
  MasterSettings old=MasterSettings.decode(legacy);
  need(old!=null&&old.encode().getInt("schema")==1&&old.offer("123")!=null&&!old.verifiedCatalog(a));
  need(old.setOffer(o("123","engine",9000),true,a)==null);
  need(old.setDay(new MasterSettings.Day(6,false,0,0,0,0)).canCommitOffersFrom(old,null));
  need(!old.canCommitOffersFrom(first,a)); // cannot revert to legacy via crafted persisted key
  need(MasterSettings.decode(first.encode().put("catalog",""))==null);
  need(MasterSettings.decode(first.encode().put("catalog","archive:"+MasterOfferCatalogScopeTest.repeat("b",64)))==null);
  JSONObject duplicate=first.encode();duplicate.getJSONArray("offers").put(duplicate.getJSONArray("offers").get(0));
  need(MasterSettings.decode(duplicate)==null);
  DemoSessionState session=DemoSessionState.empty();String raw=enc(session);
  need(new JSONObject(raw).getInt("version")==7&&DemoSessionState.read(raw,DemoSessionStoreTest.A)!=null);
  session.master.settings=first;String revised=enc(session);
  need(new JSONObject(revised).getInt("version")==9);
  need(DemoSessionState.read(revised,DemoSessionStoreTest.A).master.settings.same(first));
  need(!first.setDay(new MasterSettings.Day(0,false,0,0,0,0)).consistent(session.master));
  DemoSessionStoreTest.Fake fake=new DemoSessionStoreTest.Fake();
  DemoSessionStore store=new DemoSessionStore(fake.prefs);
  DemoSessionStore.Snapshot initial=store.readSnapshot(DemoSessionStoreTest.A);need(initial!=null&&initial.raw==null&&store.save(raw,DemoSessionStoreTest.A));
  need(store.readSnapshot(DemoSessionStoreTest.A).raw.equals(raw));
  int n=fake.commits;
  need(!store.saveMasterSettingsFrom(raw,revised,DemoSessionStoreTest.A));
  need(!store.saveMasterSettingsFrom(raw,revised,DemoSessionStoreTest.A,()->b));
  need(!store.saveMasterSettingsFrom(raw,revised,DemoSessionStoreTest.A,()->{throw new java.io.IOException("source revoked");}));
  need(fake.commits==n);
  need(store.saveMasterSettingsFrom(raw,revised,DemoSessionStoreTest.A,()->a)&&fake.commits==n+1);
  DemoSessionState reopened=store.open(DemoSessionStoreTest.A);
  need(reopened!=null&&reopened.master.settings.same(first));
  reopened.master.settings=rebound;
  need(!store.saveMasterSettingsFrom(revised,enc(reopened),DemoSessionStoreTest.A,()->b));
  reopened.master.settings=first.setDay(new MasterSettings.Day(6,false,0,0,0,0));
  String day=enc(reopened);
  need(store.saveMasterSettingsFrom(revised,day,DemoSessionStoreTest.A));
  need(!store.saveMasterSettingsFrom(revised,revised,DemoSessionStoreTest.A,()->a));
  reopened.master.settings=removed.setDay(new MasterSettings.Day(6,false,0,0,0,0));String remove=enc(reopened);
  need(store.saveMasterSettingsFrom(day,remove,DemoSessionStoreTest.A));
  reopened.master.settings=rebound.setDay(new MasterSettings.Day(6,false,0,0,0,0));
  need(store.saveMasterSettingsFrom(remove,enc(reopened),DemoSessionStoreTest.A,()->b));
  need(store.open(DemoSessionStoreTest.A).master.settings.verifiedCatalog(b));
  System.out.println("MasterPublicSettingsTest PASS "+checks+" checks; current snapshot, legacy quarantine, explicit reselect, version, calendar, CAS and fresh authority");
 }
}
