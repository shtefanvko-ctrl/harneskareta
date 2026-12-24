package org.microcore.genesis.lab;
public final class WhatsAppActivationContractTest {
    interface F { void run()throws Exception; }
    static void fail(F f)throws Exception { try{f.run();}catch(org.json.JSONException e){return;}throw new AssertionError("accepted invalid contract");}
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        check(!WhatsAppActivationContract.capabilities("{\"version\":1,\"enabled\":false}").enabled);
        check(WhatsAppActivationContract.capabilities("{\"version\":1,\"enabled\":true,\"code_length\":6,\"modes\":[\"copy_code\"]}").enabled);
        check(!WhatsAppActivationContract.capabilities("{\"version\":1,\"enabled\":true,\"code_length\":6,\"modes\":[\"one_tap\"]}").enabled);
        fail(()->WhatsAppActivationContract.capabilities("{\"version\":\"1\",\"enabled\":true}"));
        fail(()->WhatsAppActivationContract.capabilities("{\"version\":1,\"enabled\":\"true\"}"));
        fail(()->WhatsAppActivationContract.capabilities("{\"version\":1,\"enabled\":false} garbage"));
        String challenge="{\"version\":1,\"status\":\"accepted\",\"challenge_id\":\"abc\",\"masked_phone\":\"+7***00\",\"expires_in_seconds\":60,\"resend_after_seconds\":10}";
        check(WhatsAppActivationContract.challenge(challenge).id.equals("abc"));
        fail(()->WhatsAppActivationContract.challenge(challenge.replace("60","0")));
        fail(()->WhatsAppActivationContract.challenge(challenge.replace("+7***00","+77000000000")));
        String session="{\"version\":1,\"status\":\"verified\",\"challenge_id\":\"abc\",\"account_id\":\"test-account\",\"access_token\":\"synthetic-test-token-not-real\",\"masked_phone\":\"+7***00\",\"expires_in_seconds\":3600}";
        check(WhatsAppActivationContract.session(session,"abc").accountId.equals("test-account"));
        fail(()->WhatsAppActivationContract.session(session,"stale"));
        fail(()->WhatsAppActivationContract.session(session.replace("verified","accepted"),"abc"));
        System.out.println("WhatsAppActivationContractTest PASS");
    }
}
