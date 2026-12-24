package org.microcore.genesis.lab;
public final class WhatsAppActivationStateTest {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    public static void main(String[] args){
        WhatsAppActivationState s=new WhatsAppActivationState();
        long now=10000;
        check(!s.canRequest(now),"offline");
        s.capabilities(2,true,true,6);check(!s.canRequest(now),"version");
        s.capabilities(1,true,false,6);check(!s.canRequest(now),"manual unsupported");
        s.capabilities(1,true,true,6);check(s.canRequest(now),"capability");
        check(WhatsAppActivationState.normalizePhone("8 (700) 000-00-00").equals("+77000000000"),"KZ normalization");
        check(WhatsAppActivationState.normalizePhone("+1 202 555 0100").equals("+12025550100"),"international");
        check(s.request("invalid",now)==null,"invalid phone");
        WhatsAppActivationState.Ticket a=s.request("+77000000000",now);
        check(a!=null&&!s.canRequest(now),"single outstanding");
        check(!s.beginVerify("123456",now),"no fake login");
        s.cancel();check(!s.accepted(a,"id"," +7***00",60,10,now),"stale response");
        WhatsAppActivationState.Ticket b=s.request("+77000000000",now);
        check(!s.accepted(b,"id","+77000000000",60,10,now),"unmasked");
        WhatsAppActivationState.Ticket c=s.request("+77000000000",now);
        check(s.accepted(c,"opaque-a","+7***00",60,10,now),"challenge");
        check(!s.canRequest(now)&&s.canRequest(now+10000),"resend gate");
        check(!s.beginVerify("12345",now),"invalid code length");
        check(s.beginVerify("123456",now),"submit");
        check(!s.verifiedByServer(c,"different",now),"challenge binding");
        check(s.verificationRejected(c,now),"rejected");
        check(s.beginVerify("123456",now),"retry");
        check(!s.verifiedByServer(c,"opaque-a",now+60000),"expiry");
        check(s.phase(now+60000)==WhatsAppActivationState.Phase.EXPIRED,"expired");
        WhatsAppActivationState.Ticket d=s.request("+77000000000",now+60000);
        check(s.accepted(d,"opaque-b","+7***00",60,10,now+60000),"new");
        check(s.beginVerify("000000",now+60000),"new verify");
        check(s.verifiedByServer(d,"opaque-b",now+60000),"server result");
        check(s.challenge().isEmpty()&&s.maskedPhone().isEmpty(),"cleared ephemeral data");
        check(s.phase(now+60000)==WhatsAppActivationState.Phase.VERIFIED,"verified");
        s.cancel();check(s.phase(now)==WhatsAppActivationState.Phase.READY,"logout clears");
        System.out.println("WhatsAppActivationStateTest PASS");
    }
}
