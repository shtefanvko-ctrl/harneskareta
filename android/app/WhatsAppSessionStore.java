package org.microcore.genesis.lab;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;

/** Last server-verified session, encrypted using Android Keystore; never an offline access grant.
 * Current server authorization still requires auth.session.me/role validation.
 */
final class WhatsAppSessionStore {
    private static final String KEY="kareta_account_session_v1";
    private static final byte[] AAD="org.microcore.genesis.lab/session/1".getBytes(StandardCharsets.UTF_8);
    private final AtomicFile file;
    WhatsAppSessionStore(Context context){file=new AtomicFile(new File(context.getNoBackupFilesDir(),"account-session-v1.enc"));}
    private SecretKey key(boolean create)throws Exception{
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        java.security.Key existing=store.getKey(KEY,null);
        if(existing instanceof SecretKey)return (SecretKey)existing;
        if(!create)throw new IOException("session key missing");
        KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).setRandomizedEncryptionRequired(true).build());
        return gen.generateKey();
    }
    synchronized void save(WhatsAppActivationContract.Session s,long now)throws Exception{
        if(s==null||now<0||s.ttl<1||s.ttl>86400||now>Long.MAX_VALUE-s.ttl*1000L)throw new IOException("invalid session");
        JSONObject o=new JSONObject();o.put("account_id",s.accountId);o.put("access_token",s.token);o.put("masked_phone",s.masked);
        o.put("expires_at",now+s.ttl*1000L);o.put("checked_at",now);
        byte[] plaintext=o.toString().getBytes(StandardCharsets.UTF_8);
        try{
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key(true));cipher.updateAAD(AAD);
            byte[] iv=cipher.getIV();if(iv.length!=12)throw new IOException("unexpected IV");
            byte[] enc=cipher.doFinal(plaintext);
            byte[] output=ByteBuffer.allocate(1+iv.length+enc.length).put((byte)1).put(iv).put(enc).array();
            if(output.length>16384)throw new IOException("session too large");
            FileOutputStream stream=null;
            try{stream=file.startWrite();stream.write(output);file.finishWrite(stream);}
            catch(Exception e){if(stream!=null)file.failWrite(stream);throw e;}
        }finally{java.util.Arrays.fill(plaintext,(byte)0);}
    }
    synchronized WhatsAppActivationContract.Session readLastVerified(long now)throws Exception{
        if(!file.getBaseFile().exists())return null;
        if(file.getBaseFile().length()>16384)throw new IOException("session too large");
        byte[] raw=file.readFully();
        if(raw.length<29||raw.length>16384||raw[0]!=1)throw new IOException("invalid session file");
        byte[] iv=java.util.Arrays.copyOfRange(raw,1,13),enc=java.util.Arrays.copyOfRange(raw,13,raw.length);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,iv));cipher.updateAAD(AAD);
        byte[] plaintext=cipher.doFinal(enc);
        try{
            JSONObject o=new JSONObject(new String(plaintext,StandardCharsets.UTF_8));
            long expires=o.getLong("expires_at"),checked=o.getLong("checked_at");
            if(now<checked||now>=expires)return null;
            return new WhatsAppActivationContract.Session(o.getString("account_id"),o.getString("access_token"),o.getString("masked_phone"),(expires-now)/1000L);
        }finally{java.util.Arrays.fill(plaintext,(byte)0);}
    }
    synchronized void clear(){file.delete();}
}
