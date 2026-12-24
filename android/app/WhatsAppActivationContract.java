package org.microcore.genesis.lab;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import org.json.JSONTokener;

/** Proposed v1 response contract only. Does not represent a working server integration. */
final class WhatsAppActivationContract {
    static final class Capabilities {
        final boolean enabled;final int codeLength;
        Capabilities(boolean enabled,int codeLength){this.enabled=enabled;this.codeLength=codeLength;}
    }
    static final class Challenge {
        final String id,masked;final long ttl,resend;
        Challenge(String id,String masked,long ttl,long resend){this.id=id;this.masked=masked;this.ttl=ttl;this.resend=resend;}
    }
    static final class Session {
        final String accountId,token,masked;final long ttl;
        Session(String accountId,String token,String masked,long ttl){this.accountId=accountId;this.token=token;this.masked=masked;this.ttl=ttl;}
    }
    private static JSONObject root(String raw)throws JSONException{
        if(raw==null||raw.length()>16384)throw new JSONException("invalid response");
        JSONTokener t=new JSONTokener(raw);Object v=t.nextValue();
        if(!(v instanceof JSONObject)||t.nextClean()!=0)throw new JSONException("invalid response");
        JSONObject obj=(JSONObject)v;
        if(exactNumber(obj,"version")!=1)throw new JSONException("unsupported version");
        return obj;
    }
    private static long exactNumber(JSONObject o,String k)throws JSONException {
        Object v=o.get(k);
        if(!(v instanceof Integer||v instanceof Long))throw new JSONException("invalid integer");
        return ((Number)v).longValue();
    }
    private static String value(JSONObject o,String field,String regex,int max)throws JSONException {
        Object v=o.get(field);
        if(!(v instanceof String))throw new JSONException("invalid field");
        String s=(String)v;
        if(s.length()>max||!s.matches(regex))throw new JSONException("invalid field");
        return s;
    }
    private static String masked(JSONObject o)throws JSONException {
        String s=value(o,"masked_phone","[+0-9*• ()-]{3,48}",48);
        if(!s.contains("*")&&!s.contains("•"))throw new JSONException("unmasked phone");
        return s;
    }
    static Capabilities capabilities(String raw)throws JSONException{
        JSONObject o=root(raw);
        Object enabled=o.get("enabled");
        if(!(enabled instanceof Boolean))throw new JSONException("invalid enabled");
        if(!((Boolean)enabled))return new Capabilities(false,0);
        long length=exactNumber(o,"code_length");
        JSONArray modes=o.getJSONArray("modes");
        boolean copy=false;
        for(int i=0;i<modes.length();i++)if("copy_code".equals(modes.get(i)))copy=true;
        if(length<4||length>8||!copy)return new Capabilities(false,0);
        return new Capabilities(true,(int)length);
    }
    static Challenge challenge(String raw)throws JSONException {
        JSONObject o=root(raw);
        if(!"accepted".equals(value(o,"status","[a-z_]+",32)))throw new JSONException("not accepted");
        String id=value(o,"challenge_id","[A-Za-z0-9_.~-]{1,160}",160);
        long ttl=exactNumber(o,"expires_in_seconds"),resend=exactNumber(o,"resend_after_seconds");
        if(ttl<1||ttl>900||resend<0||resend>ttl)throw new JSONException("invalid timeout");
        return new Challenge(id,masked(o),ttl,resend);
    }
    static Session session(String raw,String activeChallenge)throws JSONException {
        JSONObject o=root(raw);
        if(!"verified".equals(value(o,"status","[a-z_]+",32)))throw new JSONException("not verified");
        String challenge=value(o,"challenge_id","[A-Za-z0-9_.~-]{1,160}",160);
        if(activeChallenge==null||!activeChallenge.equals(challenge))throw new JSONException("challenge mismatch");
        long ttl=exactNumber(o,"expires_in_seconds");
        if(ttl<1||ttl>86400)throw new JSONException("invalid session timeout");
        return new Session(value(o,"account_id","[A-Za-z0-9_.~-]{1,160}",160),
            value(o,"access_token","[A-Za-z0-9._~+/=-]{16,4096}",4096),masked(o),ttl);
    }
    static JSONObject requestBody(String phone,WhatsAppActivationState.Ticket ticket)throws JSONException {
        String e164=WhatsAppActivationState.normalizePhone(phone);
        if(e164.isEmpty()||ticket==null)throw new JSONException("invalid request");
        JSONObject o=new JSONObject();o.put("phone",e164);o.put("idempotency_key",ticket.idempotencyKey);o.put("client_nonce",ticket.nonce);return o;
    }
    static JSONObject verifyBody(String id,String otp,WhatsAppActivationState.Ticket ticket)throws JSONException {
        if(id==null||!id.matches("[A-Za-z0-9_.~-]{1,160}")||otp==null||!otp.matches("[0-9]{4,8}")||ticket==null)throw new JSONException("invalid verification");
        JSONObject o=new JSONObject();o.put("challenge_id",id);o.put("code",otp);o.put("client_nonce",ticket.nonce);return o;
    }
}
