package org.microcore.genesis.lab;
import android.app.Application;
import android.content.Context;
import java.io.IOException;
import java.io.File;
import android.os.Build;
/** H3B pilot only. Run in non-exported dedicated :catalog process.
 * No network or permission request, no QR parser; UI confirmation is separate.
 */
final class CatalogRouteApproval implements CatalogPilotRouteFlow.Authority {
 private static native byte[] nativeChallenge(String state,String owner);
 private static native String nativeAccept(String state,byte[] signed);
 private static native String nativeApprovalToken(String state,String owner,String route);
 private static native boolean nativeRevoke();
 private final String state,owner;
 private final CatalogLifecycleGate.Lease lifecycle;
 CatalogRouteApproval(Context context,CatalogLifecycleGate.Lease lifecycle)throws IOException{
  lifecycle.requireHeld();this.lifecycle=lifecycle;
  Context app=context.getApplicationContext();
  if(Build.VERSION.SDK_INT<31||!(app.getPackageName()+":catalog").equals(Application.getProcessName()))
   throw new IOException("catalog route approval unavailable");
  CatalogPairPin pair=CatalogPairPin.read(app);if(pair==null)throw new IOException("verified pairing required");
  this.state=new File(app.getNoBackupFilesDir(),"genesis-lab").getAbsolutePath();this.owner=pair.owner;
  try{System.loadLibrary("microcore_android");}catch(LinkageError|RuntimeException e){throw new IOException("native library unavailable",e);}
 }
 public byte[] challenge()throws IOException{
  lifecycle.requireHeld();
  try{byte[] b=nativeChallenge(state,owner);if(b==null||b.length!=104)throw new IOException("catalog challenge refused");return b.clone();}
  catch(LinkageError|RuntimeException e){throw new IOException("catalog challenge unavailable",e);}
 }
 /** Only after the user chooses the displayed operator response. */
 public String accept(byte[] signed)throws IOException{
  lifecycle.requireHeld();
  if(signed==null||signed.length!=176){revoke();throw new IOException("invalid signed route descriptor");}
  try{String route=nativeAccept(state,signed.clone());if(route==null)throw new IOException("catalog route refused");
   CatalogLanRoute parsed=CatalogLanRoute.parse(route);if(!parsed.socket.equals(route)||!CatalogDatasetSpec.digest(nativeApprovalToken(state,owner,route)))throw new IOException("catalog route readback refused");
   return route;
  }catch(IOException|LinkageError|RuntimeException e){revoke();throw new IOException("catalog route unavailable",e);}
 }
 /** Called before Java process binding and each new native session. */
 private String token(String route)throws IOException{
  lifecycle.requireHeld();
  try{if(!CatalogLanRoute.parse(route).socket.equals(route))throw new IOException("catalog route not approved");
   String token=nativeApprovalToken(state,owner,route);if(!CatalogDatasetSpec.digest(token))throw new IOException("catalog route not approved");return token;
  }catch(LinkageError|RuntimeException e){throw new IOException("catalog route unavailable",e);}
 }
 public void requireApproved(String route)throws IOException{token(route);}
 CatalogWorkerTransport.NativeFactory factory(String exactRoute)throws IOException{
  CatalogRouteToken pinned=new CatalogRouteToken(()->token(exactRoute));
  return prior->new CatalogCheckedNative(state,owner,prior,pinned.exact());
 }
 public void revoke(){try{if(!nativeRevoke())throw new IllegalStateException("native revoke refused");}catch(LinkageError|RuntimeException e){throw new IllegalStateException("native revoke unconfirmed",e);}}
}
