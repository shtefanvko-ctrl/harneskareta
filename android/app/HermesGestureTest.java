package org.microcore.genesis.lab;
final class HermesGestureTest {
 public static void main(String[] args){
  if(HermesGesture.visible(true,3,-40,true)||!HermesGesture.visible(false,3,24,true))throw new AssertionError("hide and reveal");
  if(!HermesGesture.visible(true,80,-40,true)||HermesGesture.visible(false,80,40,true))throw new AssertionError("horizontal ignored");
  if(!HermesGesture.visible(true,0,-80,false)||HermesGesture.visible(false,0,80,false))throw new AssertionError("map/excluded ignored");
  if(!HermesGesture.visible(true,0,-8,true)||HermesGesture.visible(false,0,8,true))throw new AssertionError("tap ignored");
  System.out.println("HermesGestureTest passed");
 }
}
