package org.microcore.genesis.lab;
import java.net.MalformedURLException;
import java.net.URL;
final class KaretaApiOriginTest {
    public static void main(String[] args)throws Exception{
        for(String action:new String[]{"services.catalog","masters.catalog&type=all","auth.whatsapp.capabilities","auth.whatsapp.request","auth.whatsapp.verify"}){
            URL u=KaretaApiOrigin.action(action);
            if(!u.toString().equals("https://s.kareta.kz/api/db.php?action="+action)||!"https".equals(u.getProtocol())
                    ||!"s.kareta.kz".equals(u.getHost())||!"/api/db.php".equals(u.getPath())||u.getUserInfo()!=null||u.getRef()!=null)
                throw new AssertionError("origin drift");
        }
        for(String action:new String[]{null,"","https://other.example/","services.catalog&url=https://other.example","auth.whatsapp.request#x","../","masters.catalog&type=private"}){
            try{KaretaApiOrigin.action(action);throw new AssertionError("accepted unknown action");}catch(MalformedURLException expected){}
        }
        System.out.println("KaretaApiOriginTest PASS: exact HTTPS origin, action allowlist, no alternate routing");
    }
}
