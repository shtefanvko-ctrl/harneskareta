package org.microcore.genesis.lab;
import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
/** Pair pin lives in no-backup app storage. Only call recordVerifiedPair inside successful nativePair branch. */
final class CatalogPairPin {
    final String owner,route;
    private CatalogPairPin(String owner,String route){this.owner=owner;this.route=route;}
    private static AtomicFile file(Context c){return new AtomicFile(new File(c.getNoBackupFilesDir(),"catalog-paired-owner-v1"));}
    private static boolean privateRoute(String r){
        if(r==null||!r.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}:[0-9]{1,5}"))return false;
        try{
            String[] parts=r.split(":");String[] ip=parts[0].split("\\.");int[] n=new int[4];
            for(int i=0;i<4;i++){n[i]=Integer.parseInt(ip[i]);if(n[i]>255||!Integer.toString(n[i]).equals(ip[i]))return false;}
            int port=Integer.parseInt(parts[1]);if(port<1||port>65535||n[3]==255)return false;
            return n[0]==10||n[0]==172&&n[1]>=16&&n[1]<=31||n[0]==192&&n[1]==168;
        }catch(RuntimeException e){return false;}
    }
    static CatalogPairPin read(Context c)throws IOException{
        AtomicFile f=file(c);
        try(FileInputStream in=f.openRead()){
            byte[] b=new byte[256];int n=0;while(n<b.length){int x=in.read(b,n,b.length-n);if(x<0)break;n+=x;}
            if(n==0||n==b.length)throw new IOException("invalid pair pin");
            String[] values=new String(b,0,n,StandardCharsets.US_ASCII).split("\n",-1);
            if(values.length!=2||!CatalogDatasetSpec.digest(values[0])||!privateRoute(values[1]))throw new IOException("invalid pair pin");
            return new CatalogPairPin(values[0],values[1]);
        }catch(FileNotFoundException e){return null;}
    }
    static void recordVerifiedPair(Context c,String owner,String route)throws IOException{
        if(!CatalogDatasetSpec.digest(owner)||!privateRoute(route))throw new IOException("invalid authenticated pairing");
        AtomicFile f=file(c);FileOutputStream out=null;
        try{out=f.startWrite();out.write((owner+"\n"+route).getBytes(StandardCharsets.US_ASCII));out.getFD().sync();f.finishWrite(out);out=null;}
        catch(IOException e){if(out!=null)f.failWrite(out);throw e;}
        CatalogPairPin actual=read(c);if(actual==null||!owner.equals(actual.owner)||!route.equals(actual.route))throw new IOException("pin readback");
    }
}
