package org.microcore.genesis.lab;
import javax.net.ssl.HttpsURLConnection;
import java.net.URL;
import java.io.*;
import java.security.cert.Certificate;
import java.nio.charset.StandardCharsets;
final class WhatsAppActivationHttpTest {
    static final class Fake extends HttpsURLConnection {
        int code=200; String mime="application/json"; byte[] raw; boolean closed;
        ByteArrayOutputStream sent=new ByteArrayOutputStream();
        Fake(URL url,String s){super(url);raw=s.getBytes(StandardCharsets.UTF_8);}
        public void disconnect(){closed=true;}
        public boolean usingProxy(){return false;}
        public void connect(){}
        public String getCipherSuite(){return "synthetic";}
        public Certificate[] getLocalCertificates(){return null;}
        public Certificate[] getServerCertificates(){return null;}
        public int getResponseCode(){return code;}
        public String getContentType(){return mime;}
        public long getContentLengthLong(){return raw.length;}
        public InputStream getInputStream(){return new ByteArrayInputStream(raw);}
        public OutputStream getOutputStream(){return sent;}
    }
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    interface F{void run()throws Exception;}
    static void rejects(F f)throws Exception{try{f.run();}catch(IOException e){return;}throw new AssertionError("unexpected response accepted");}
    public static void main(String[] a)throws Exception{
        Fake[] last=new Fake[1];
        WhatsAppActivationHttp http=new WhatsAppActivationHttp(url->last[0]=new Fake(url,"{\"version\":1,\"enabled\":true,\"code_length\":6,\"modes\":[\"copy_code\"]}"));
        check(http.capabilities().enabled);
        check(last[0].getURL().toString().equals("https://s.kareta.kz/api/db.php?action=auth.whatsapp.capabilities"));
        check(last[0].getRequestMethod().equals("GET")&&!last[0].getInstanceFollowRedirects()&&last[0].closed);
        WhatsAppActivationState state=new WhatsAppActivationState();state.capabilities(1,true,true,6);
        WhatsAppActivationState.Ticket ticket=state.request("+77000000000",1);
        http=new WhatsAppActivationHttp(url->last[0]=new Fake(url,"{\"version\":1,\"status\":\"accepted\",\"challenge_id\":\"id\",\"masked_phone\":\"+7***00\",\"expires_in_seconds\":60,\"resend_after_seconds\":10}"));
        check(http.request("+77000000000",ticket).id.equals("id"));
        check(last[0].getRequestMethod().equals("POST")&&last[0].sent.toString("UTF-8").contains(ticket.idempotencyKey));
        check(!last[0].getInstanceFollowRedirects()&&last[0].closed);
        rejects(()->new WhatsAppActivationHttp(url->{Fake x=new Fake(url,"");x.code=302;return x;}).capabilities());
        rejects(()->new WhatsAppActivationHttp(url->{Fake x=new Fake(url,"<html>");x.mime="text/html";return x;}).capabilities());
        rejects(()->new WhatsAppActivationHttp(url->new Fake(url,new String(new char[17000]).replace('\0','x'))).capabilities());
        System.out.println("WhatsAppActivationHttpTest PASS (synthetic HTTPS only)");
    }
}
