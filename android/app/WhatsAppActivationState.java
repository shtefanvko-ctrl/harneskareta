package org.microcore.genesis.lab;

import java.util.UUID;

/** Ephemeral, UI-independent WhatsApp challenge lifecycle. No OTP or token retained here. */
final class WhatsAppActivationState {
    enum Phase { UNAVAILABLE, READY, REQUESTING, CODE, VERIFYING, VERIFIED, EXPIRED }
    static final class Ticket {
        final String nonce, idempotencyKey;
        final long generation;
        private Ticket(long generation) {
            this.generation=generation;
            nonce=UUID.randomUUID().toString();
            idempotencyKey=UUID.randomUUID().toString();
        }
    }
    private Phase phase=Phase.UNAVAILABLE;
    private long generation, expiry, resend;
    private int length;
    private String challenge="",masked="";
    private Ticket ticket;
    Phase phase(long now) {
        if((phase==Phase.CODE||phase==Phase.VERIFYING)&&now>=expiry) {
            invalidate();phase=Phase.EXPIRED;
        }
        return phase;
    }
    /** A strict versioned capability response is required before exposing a send action. */
    void capabilities(int version,boolean enabled,boolean copyCode,int codeLength) {
        invalidate();length=0;
        if(version==1&&enabled&&copyCode&&codeLength>=4&&codeLength<=8){
            length=codeLength;phase=Phase.READY;
        }else phase=Phase.UNAVAILABLE;
    }
    boolean canRequest(long now) {
        Phase p=phase(now);
        return p==Phase.READY||p==Phase.EXPIRED||(p==Phase.CODE&&now>=resend);
    }
    static String normalizePhone(String raw) {
        if(raw==null)return "";
        String s=raw.trim().replaceAll("[ ()-]","");
        if(s.matches("8[0-9]{10}"))s="+7"+s.substring(1);
        if(s.matches("7[0-9]{10}"))s="+"+s;
        return s.matches("\\+[1-9][0-9]{7,14}")?s:"";
    }
    Ticket request(String rawPhone,long now) {
        if(!canRequest(now)||normalizePhone(rawPhone).isEmpty())return null;
        invalidate();phase=Phase.REQUESTING;ticket=new Ticket(generation);return ticket;
    }
    boolean accepted(Ticket t,String id,String maskedPhone,long ttlSeconds,long retrySeconds,long now) {
        if(phase!=Phase.REQUESTING||!same(t))return false;
        if(id==null||!id.matches("[A-Za-z0-9_.~-]{1,160}")||maskedPhone==null||
            maskedPhone.length()>48||!maskedPhone.matches("[+0-9*• ()-]{3,48}")||
            (!maskedPhone.contains("*")&&!maskedPhone.contains("•"))||
            ttlSeconds<1||ttlSeconds>900||retrySeconds<0||retrySeconds>ttlSeconds||
            now<0||now>Long.MAX_VALUE-900000L){
            invalidate();phase=Phase.READY;return false;
        }
        challenge=id;masked=maskedPhone;expiry=now+ttlSeconds*1000;
        resend=now+retrySeconds*1000;phase=Phase.CODE;return true;
    }
    boolean requestFailed(Ticket t) {
        if(phase!=Phase.REQUESTING||!same(t))return false;
        invalidate();phase=Phase.READY;return true;
    }
    String challenge(){return challenge;}
    String maskedPhone(){return masked;}
    long expiresIn(long now){return phase(now)==Phase.CODE||phase==Phase.VERIFYING?Math.max(0,expiry-now):0;}
    long resendIn(long now){return phase(now)==Phase.CODE?Math.max(0,resend-now):0;}
    boolean beginVerify(String code,long now) {
        if(phase(now)!=Phase.CODE||code==null||!code.matches("[0-9]{"+length+"}"))return false;
        phase=Phase.VERIFYING;return true;
    }
    Ticket currentTicket(){return ticket;}
    /** Never call on WhatsApp autofill: only authenticated, validated server verify response. */
    boolean verifiedByServer(Ticket t,String echoedChallenge,long now) {
        if(phase(now)!=Phase.VERIFYING||!same(t)||!challenge.equals(echoedChallenge))return false;
        invalidate();phase=Phase.VERIFIED;return true;
    }
    boolean verificationRejected(Ticket t,long now) {
        if(phase(now)!=Phase.VERIFYING||!same(t))return false;
        phase=Phase.CODE;return true;
    }
    void cancel(){invalidate();phase=length==0?Phase.UNAVAILABLE:Phase.READY;}
    private boolean same(Ticket t){return t!=null&&ticket==t&&t.generation==generation;}
    private void invalidate(){generation++;ticket=null;challenge="";masked="";expiry=resend=0;}
}
