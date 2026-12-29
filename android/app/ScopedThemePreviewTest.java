package org.microcore.genesis.lab;
final class ScopedThemePreviewTest{
 static int n;static void ok(boolean b){if(!b)throw new AssertionError(n);n++;}
 public static void main(String[] a){
  for(ThemePalette.Theme saved:ThemePalette.Theme.values())for(ThemePalette.Theme next:ThemePalette.Theme.values()){
   ScopedThemePreview p=new ScopedThemePreview();Object owner=new Object(),other=new Object();
   ok(p.visible(owner,saved)==saved&&p.visible(other,saved)==saved);
   ok(p.choose(owner,saved,next)==(saved!=next));ok(p.visible(owner,saved)==next);
   ok(p.visible(other,saved)==saved&&p.visible(null,saved)==saved);
   ok(!p.choose(null,saved,next));ok(!p.choose(owner,saved,null));
   if(saved!=next){ok(!p.choose(other,saved,next));ok(!p.cancel(other));ok(p.visible(owner,saved)==next);ok(p.cancel(owner));}
   ok(p.visible(owner,saved)==saved);ok(!p.cancel(owner));ok(!p.cancel(null));
   // Successful save changes the confirmed palette independently of preview.
   p.choose(owner,saved,next);p.cancel(owner);ok(p.visible(owner,next)==next&&p.visible(other,next)==next);
  }
  System.out.println("PASS "+n+" owner-scoped theme preview cases, explicit cancellation and saved baseline");
 }
}
