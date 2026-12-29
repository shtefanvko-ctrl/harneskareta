package org.microcore.genesis.lab;

import java.util.*;
import org.json.*;

final class MasterOfferCatalogScopeTest {
    static String repeat(String s,int n){StringBuilder b=new StringBuilder();for(int i=0;i<n;i++)b.append(s);return b.toString();}
    static int checks;
    static void check(boolean b) { if (!b) throw new AssertionError("check " + (++checks)); checks++; }
    static final String OWNER = repeat("a",64), MANIFEST = repeat("b",64);
    static final String ARCHIVE = "archive:" + CatalogSeedReader.ARCHIVE_SHA;
    static final String SIGNED = "signed:" + OWNER + ":1:" + MANIFEST;
    static String synthetic() throws JSONException {
        JSONObject json = new JSONObject();
        json.put("schema",1).put("source","synthetic test only")
          .put("service_snapshot_date","2026-12-29").put("product_snapshot_date","2026-12-29")
          .put("service_categories",new JSONArray()
             .put(new JSONObject().put("id","engine").put("title","Двигатель"))
             .put(new JSONObject().put("id","diagnostics").put("title","Диагностика"))
             .put(new JSONObject().put("id","electrical").put("title","Unknown caption"))
             .put(new JSONObject().put("id","other").put("title","Other")))
          .put("services",new JSONArray()
             .put(new JSONObject().put("id","123").put("title","A").put("category","engine"))
             .put(new JSONObject().put("id","service-2").put("title","B").put("category","diagnostics"))
             .put(new JSONObject().put("id","third").put("title","C").put("category","electrical"))
             .put(new JSONObject().put("id","other").put("title","D").put("category","other")))
          .put("product_categories",new JSONArray().put(new JSONObject().put("id","product").put("title","P")))
          .put("products",new JSONArray().put(new JSONObject().put("id","product-only").put("title","P").put("category","product")))
          .put("vehicles",new JSONArray().put(new JSONObject().put("id","v").put("title","V").put("source","synthetic")))
          .put("oem",new JSONArray().put(new JSONObject().put("id","o").put("oe_number","O").put("source_url","synthetic")));
        return json.toString();
    }
    public static void main(String[] args) throws Exception {
        check(MasterOfferCatalogScope.validKey(ARCHIVE));
        check(MasterOfferCatalogScope.validKey(SIGNED));
        check(MasterOfferCatalogScope.validKey("signed:"+OWNER+":"+Long.MAX_VALUE+":"+MANIFEST));
        for (String invalid: Arrays.asList(null,"","archive:"+OWNER,"owner-services:"+OWNER,
            SIGNED+":x","signed:"+OWNER+":0:"+MANIFEST,"signed:"+OWNER+":01:"+MANIFEST,
            "signed:"+OWNER+":-1:"+MANIFEST,"signed:"+OWNER+":9223372036854775808:"+MANIFEST,
            "signed:"+repeat("0",64)+":1:"+MANIFEST,"signed:"+OWNER+":1:"+repeat("0",64),
            "signed:"+OWNER.toUpperCase(Locale.ROOT)+":1:"+MANIFEST))
            check(!MasterOfferCatalogScope.validKey(invalid));
        String raw=synthetic();
        MasterOfferCatalogScope a=MasterOfferCatalogScope.fromVerifiedRead(new CatalogSeedReader.Read(raw,"fixture",ARCHIVE));
        check(a.identity().equals(ARCHIVE));
        check(a.exact(ARCHIVE,"engine","123")!=null);
        check(a.exact(ARCHIVE,"diagnostics","service-2")!=null);
        check(a.exact(ARCHIVE,"electrical","third")==null);
        check(a.exact(ARCHIVE,"other","other")==null);
        check(a.exact(ARCHIVE,"product","product-only")==null);
        check(a.exact(ARCHIVE,"engine","service-2")==null);
        check(a.exact(ARCHIVE,"engine","unknown")==null);
        check(a.exact(null,"engine","123")==null);
        check(a.exact(SIGNED,"engine","123")==null);
        check(a.exact(ARCHIVE,null,"123")==null);
        check(a.exact(ARCHIVE,"engine",null)==null);
        check(a.categories(new HashSet<>(Arrays.asList("engine","diagnostics","electrical","other"))).size()==2);
        check(a.categories(Collections.singleton("diagnostics")).size()==1);
        check(a.categories(Collections.singleton("other")).isEmpty());
        check(a.categories(null).isEmpty());
        check(a.items("engine","A").size()==1&&a.items("engine","missing").isEmpty());
        check(a.items("electrical","").isEmpty()&&a.items("other","").isEmpty());
        MasterOfferCatalogScope s=MasterOfferCatalogScope.fromVerifiedRead(new CatalogSeedReader.Read(raw,"fixture",SIGNED));
        check(s.exact(SIGNED,"engine","123")!=null);
        check(s.exact(ARCHIVE,"engine","123")==null);
        check(s.exact("signed:"+OWNER+":2:"+MANIFEST,"engine","123")==null);
        try { MasterOfferCatalogScope.fromVerifiedRead(new CatalogSeedReader.Read(raw,"fixture","owner-services:"+OWNER)); throw new AssertionError(); }
        catch (JSONException expected) { checks++; }
        try { MasterOfferCatalogScope.fromVerifiedRead(new CatalogSeedReader.Read("{}","fixture",SIGNED)); throw new AssertionError(); }
        catch (JSONException expected) { checks++; }
        System.out.println("MasterOfferCatalogScopeTest PASS "+checks+" checks; exact snapshot key, verified category caption, no private identity or stale rebinding");
    }
}
