package org.microcore.genesis.lab;

/** Non-consuming vertical gesture: panel reveals continuously, then settles at release. */
final class HermesGesture {
 static boolean visible(boolean shown,float dxDp,float dyDp,boolean eligible){
  if(!eligible||Math.abs(dyDp)<Math.abs(dxDp)*1.3f)return shown;
  if(shown&&dyDp<=-32f)return false;
  if(!shown&&dyDp>=20f)return true;
  return shown;
 }
 static float clamp(float f){return Math.max(0f,Math.min(1f,f));}
 static boolean vertical(float dxDp,float dyDp){
  return Math.abs(dyDp)>=8f&&Math.abs(dyDp)>=Math.abs(dxDp)*1.3f;
 }
 static boolean horizontal(float dxDp,float dyDp){
  return Math.abs(dxDp)>=8f&&Math.abs(dxDp)>Math.abs(dyDp)*1.3f;
 }
 static float progress(float start,float dyDp,float heightDp){
  return heightDp>0f?clamp(start+dyDp/heightDp):clamp(start);
 }
}
