package org.microcore.genesis.lab;
import java.nio.file.Path;
/** Missing native module is unavailable, not proof that the file is corrupt. */
final class CatalogNativeFileVerifier implements CatalogPartWriter.Verifier {
    private static native String nativeStamp(String path);
    static String stamp(Path path){try{return nativeStamp(path.toString());}catch(LinkageError|RuntimeException e){return null;}}
    static CatalogPartWriter.Verifier cached(){return new CatalogStampVerifier(new CatalogNativeFileVerifier(),CatalogNativeFileVerifier::stamp);}
    private static native int nativeVerifyStatus(String path,long size,String expected);
    public int status(Path path,CatalogReceipt.Entry entry){
        try{
            int result=nativeVerifyStatus(path.toString(),entry.size,entry.digest);
            return result==0||result==1?result:-1;
        }catch(LinkageError|RuntimeException ex){return -1;}
    }
}
