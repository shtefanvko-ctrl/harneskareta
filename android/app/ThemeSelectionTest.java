package org.microcore.genesis.lab;
final class ThemeSelectionTest {
 public static void main(String[] args){
  ThemeSelection local=ThemeSelection.restore(null);
  if(local.active!=ThemePalette.Theme.BRAND||local.choose(null)!=local||local.choose(local.active)!=local)throw new AssertionError("default/no-op");
  if(ThemeSelection.restore("corrupt").active!=ThemePalette.Theme.BRAND)throw new AssertionError("invalid fallback");
  for(ThemePalette.Theme t:ThemePalette.Theme.values()){
   ThemeSelection next=local.choose(t);
   if(next.active!=t||next.choose(t)!=next||ThemeSelection.restore(next.stored()).active!=t)throw new AssertionError("round trip/idempotence");
   if(local.active!=ThemePalette.Theme.BRAND)throw new AssertionError("mutated prior state");
  }
  System.out.println("ThemeSelection: persistence round trip, no-op repeated selection, invalid fallback PASS");
 }
}
