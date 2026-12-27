package org.microcore.genesis.lab;
final class HermesGestureTest {
 public static void main(String[] args){
  if(HermesGesture.visible(true,3,-40,true)||!HermesGesture.visible(false,3,24,true))throw new AssertionError("hide and reveal");
  if(!HermesGesture.visible(true,80,-40,true)||HermesGesture.visible(false,80,40,true))throw new AssertionError("horizontal ignored");
  if(!HermesGesture.visible(true,0,-80,false)||HermesGesture.visible(false,0,80,false))throw new AssertionError("map/excluded ignored");
  if(!HermesGesture.visible(true,0,-8,true)||HermesGesture.visible(false,0,8,true))throw new AssertionError("tap ignored");
  if(!HermesGesture.vertical(3,-9)||HermesGesture.vertical(8,-9)||HermesGesture.vertical(0,7))throw new AssertionError("axis and slop");
  if(!HermesGesture.horizontal(20,3)||HermesGesture.horizontal(3,20))throw new AssertionError("horizontal lock");
  if(HermesGesture.progress(1f,-20,80)!=.75f||HermesGesture.progress(1f,-40,80)!=.5f||HermesGesture.progress(1f,-80,80)!=0f)throw new AssertionError("continuous collapse");
  if(HermesGesture.progress(0f,20,80)!=.25f||HermesGesture.progress(0f,40,80)!=.5f||HermesGesture.progress(0f,80,80)!=1f)throw new AssertionError("continuous expansion");
  if(HermesGesture.progress(.5f,-40,80)!=0f||HermesGesture.progress(.5f,40,80)!=1f||HermesGesture.progress(.5f,80,0)!=.5f)throw new AssertionError("reversal and bounded progress");
  System.out.println("HermesGestureTest passed");
 }
}
