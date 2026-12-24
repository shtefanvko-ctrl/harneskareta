package org.microcore.genesis.lab;

import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** Fixed-origin HTTPS transport. No redirects, log output, credentials or retries.
 * Controller must only call request/verify after explicit user action and v1 capability check.
 */
final class WhatsAppActivationHttp {
    private static final String ORIGIN="https://kareta.kz/api/db.php?action=";
    private static final int MAX=16384;
    interface Open { HttpsURLConnection open(URL url)throws IOException; }
    private final Open open;
    WhatsAppActivationHttp(){this(url->(HttpsURLConnection)url.openConnection());}
    WhatsAppActivationHttp(Open open){this.open=open;}
    WhatsAppActivationContract.Capabilities capabilities()throws Exception{
        return WhatsAppActivationContract.capabilities(exchange("auth.whatsapp.capabilities",null));
    }
    WhatsAppActivationContract.Challenge request(String phone,WhatsAppActivationState.Ticket ticket)throws Exception{
        return WhatsAppActivationContract.challenge(exchange("auth.whatsapp.request",WhatsAppActivationContract.requestBody(phone,ticket)));
    }
    WhatsAppActivationContract.Session verify(String challenge,String otp,WhatsAppActivationState.Ticket ticket)throws Exception{
        return WhatsAppActivationContract.session(exchange("auth.whatsapp.verify",WhatsAppActivationContract.verifyBody(challenge,otp,ticket)),challenge);
    }
    private String exchange(String action,JSONObject payload)throws IOException {
        HttpsURLConnection conn=open.open(new URL(ORIGIN+action));
        try{
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(7000);conn.setReadTimeout(10000);conn.setUseCaches(false);
            conn.setRequestProperty("Accept","application/json");
            conn.setRequestProperty("Cache-Control","no-store");
            conn.setRequestMethod(payload==null?"GET":"POST");
            if(payload!=null){
                byte[] body=payload.toString().getBytes(StandardCharsets.UTF_8);
                if(body.length>2048)throw new IOException("request too large");
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type","application/json; charset=UTF-8");
                conn.setFixedLengthStreamingMode(body.length);
                try(OutputStream out=conn.getOutputStream()){out.write(body);}
                finally{java.util.Arrays.fill(body,(byte)0);}
            }
            int code=conn.getResponseCode();
            if(code<200||code>=300)throw new IOException("service unavailable");
            String media=conn.getContentType();
            if(media==null||!media.split(";",2)[0].trim().equalsIgnoreCase("application/json"))
                throw new IOException("unsupported response");
            long expected=conn.getContentLengthLong();
            if(expected>MAX)throw new IOException("response too large");
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[2048];int n,total=0;
                while((n=in.read(buf))!=-1){
                    if(n==0)continue;
                    total+=n;if(total>MAX)throw new IOException("response too large");
                    out.write(buf,0,n);
                }
                return new String(out.toByteArray(),StandardCharsets.UTF_8);
            }
        }finally{conn.disconnect();}
    }
}
