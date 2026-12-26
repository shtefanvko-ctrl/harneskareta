package org.microcore.genesis.lab;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.json.*;
/** Offline validation of captured isolated five-route evidence using the actual APK contract.
 * No requests, credentials or production network use; receipts alone do not establish server provenance. */
public final class ApiReceiptGate {
    static void require(boolean ok,String message){if(!ok)throw new IllegalArgumentException(message);}
    private static JSONObject obj(String s){JSONTokener t=new JSONTokener(s);Object v=t.nextValue();require(v instanceof JSONObject&&t.nextClean()==0,"JSON object required");return (JSONObject)v;}
    static final String[] ACTIONS={"services.catalog","masters.catalog&type=all","auth.whatsapp.capabilities","auth.whatsapp.request","auth.whatsapp.verify"};
    static void proof(JSONObject receipt)throws Exception{
        require(Boolean.TRUE.equals(receipt.get("isolated_fixture")),"only isolated fixture evidence");
        String mode=receipt.getString("mode");require(mode.equals("disabled")||mode.equals("synthetic_provider"),"unknown mode");
        JSONArray a=receipt.getJSONArray("routes");require(a.length()==5,"all five routes required");
        Map<String,JSONObject> by=new HashMap<>();
        for(int i=0;i<a.length();i++){
            JSONObject r=a.getJSONObject(i);String action=r.getString("action");
            require(Arrays.asList(ACTIONS).contains(action)&&!by.containsKey(action),"bad/duplicate action");
            require(KaretaApiOrigin.action(action).toString().equals(r.getString("url")),"wrong URL");
            boolean post=action.endsWith(".request")||action.endsWith(".verify");
            require((post?"POST":"GET").equals(r.getString("method")),"wrong method");
            require("application/json".equalsIgnoreCase(r.getString("media").split(";",2)[0].trim()),"wrong content type");
            require(Boolean.FALSE.equals(r.get("redirected")),"redirect forbidden");
            String s=r.getString("body");require(s.getBytes(StandardCharsets.UTF_8).length<=(action.startsWith("auth.")?16384:512*1024),"body exceeds fixture cap");
            obj(s);
            Object status=r.get("status");require(status instanceof Integer&&((Integer)status)>=100&&((Integer)status)<=599,"invalid HTTP status");
            if(post){
                JSONObject payload=r.getJSONObject("payload");
                Set<String> fields=action.endsWith(".request")?new HashSet<>(Arrays.asList("phone","idempotency_key","client_nonce")):new HashSet<>(Arrays.asList("challenge_id","code","client_nonce"));
                require(payload.keySet().equals(fields),"wrong request body: action belongs in query");
                for(String field:fields)require(payload.get(field) instanceof String&&!payload.getString(field).isEmpty(),"invalid request field");
                if(action.endsWith(".request"))require(payload.getString("phone").equals(WhatsAppActivationState.normalizePhone(payload.getString("phone"))),"invalid E.164 fixture");
                else require(payload.getString("code").matches("[0-9]{4,8}"),"invalid fixture OTP");
            }else require(!r.has("payload"),"GET must not carry body");
            by.put(action,r);
        }
        JSONObject s=by.get(ACTIONS[0]),p=by.get(ACTIONS[1]),c=by.get(ACTIONS[2]),r=by.get(ACTIONS[3]),v=by.get(ACTIONS[4]);
        require(s.getInt("status")==200&&p.getInt("status")==200&&c.getInt("status")==200,"catalog/capability HTTP not 200");
        CatalogSnapshot snapshot=CatalogSnapshot.fromPublic(s.getString("body"),p.getString("body"),1);
        WhatsAppActivationContract.Capabilities cap=WhatsAppActivationContract.capabilities(c.getString("body"));
        if(mode.equals("disabled")){
            require(!cap.enabled,"unexpected enabled provider");
            require(Boolean.FALSE.equals(obj(c.getString("body")).get("enabled")),"disabled must be explicit");
            for(JSONObject x:Arrays.asList(r,v)){
                int status=x.getInt("status");require(status==403||status==409||status==503,"missing/unsupported route or wrongful success");
                JSONObject body=obj(x.getString("body"));
                require(!body.has("access_token")&&!body.has("challenge_id")&&!body.has("account_id"),"disabled provider emitted sensitive result");
                require(!"accepted".equals(body.optString("status"))&&!"verified".equals(body.optString("status")),"disabled success");
            }
        }else{
            require(cap.enabled,"synthetic provider not enabled");
            require(r.getInt("status")>=200&&r.getInt("status")<300&&v.getInt("status")>=200&&v.getInt("status")<300,"synthetic provider response not successful");
            WhatsAppActivationContract.Challenge ch=WhatsAppActivationContract.challenge(r.getString("body"));
            require(ch.id.equals(v.getJSONObject("payload").getString("challenge_id")),"verify payload challenge mismatch");
            WhatsAppActivationContract.Session se=WhatsAppActivationContract.session(v.getString("body"),ch.id);
            require(se.accountId.startsWith("test-")&&se.token.startsWith("synthetic-"),"non-fixture session prohibited");
        }
        System.out.println("PASS offline exact APK catalog+OTP response gate; mode="+mode+"; displayed synthetic cards="+snapshot.cards.size());
    }
    public static void main(String[] args)throws Exception{
        require(args.length==1,"one receipt file");Path p=Paths.get(args[0]);require(Files.size(p)<=4*1024*1024,"receipt too large");
        proof(obj(new String(Files.readAllBytes(p),StandardCharsets.UTF_8)));
    }
}
