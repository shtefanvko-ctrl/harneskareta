package org.microcore.genesis.lab;
import java.net.MalformedURLException;
import java.net.URL;
/** Fixed owner-approved HTTPS API. Platform identity and LAN pairing are separate. */
final class KaretaApiOrigin {
    static final String BASE="https://s.kareta.kz/api/";
    private KaretaApiOrigin(){}
    static URL action(String action)throws MalformedURLException {
        if("services.catalog".equals(action)||"masters.catalog&type=all".equals(action)
                ||"auth.whatsapp.capabilities".equals(action)||"auth.whatsapp.request".equals(action)
                ||"auth.whatsapp.verify".equals(action)){
            return new URL(BASE+"db.php?action="+action);
        }
        throw new MalformedURLException("Unsupported KARETA API action");
    }
}
