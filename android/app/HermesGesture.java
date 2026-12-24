package org.microcore.genesis.lab;
/** Gesture decides visibility only after a completed vertical swipe. Does not consume child touches. */
final class HermesGesture {
 static boolean visible(boolean shown,float dxDp,float dyDp,boolean eligible){
  if(!eligible||Math.abs(dyDp)<Math.abs(dxDp)*1.3f)return shown;
  if(shown&&dyDp<=-32f)return false;
  if(!shown&&dyDp>=20f)return true;
  return shown;
 }
}
