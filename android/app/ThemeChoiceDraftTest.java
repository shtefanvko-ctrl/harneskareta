package org.microcore.genesis.lab;
final class ThemeChoiceDraftTest {
 static int n;
 static void check(boolean b){if(!b)throw new AssertionError(n);n++;}
 public static void main(String[] a){
  for(ThemePalette.Theme baseline:ThemePalette.Theme.values()){
   ThemePalette p=ThemePalette.select(baseline);
   check(ThemeChoiceDraft.swatch(p)==(p.dark?p.accentText:p.accentFill));
   for(ThemePalette.Theme next:ThemePalette.Theme.values()){
    ThemeChoiceDraft d=new ThemeChoiceDraft(baseline);
    check(d.selected()==baseline);
    check(d.choose(next)==(next!=baseline));check(d.selected()==next);
    check(!d.choose(null));check(!d.choose(next));check(!d.complete(true));
    check(d.beginApply()==next);check(d.beginApply()==null);check(!d.choose(baseline));
    check(!d.complete(false));check(d.selected()==next); // persistence failed: modal remains available
    check(d.beginApply()==next);check(d.complete(true));check(d.beginApply()==null);
    check(!d.choose(baseline));check(!d.complete(false));
    ThemeChoiceDraft canceled=new ThemeChoiceDraft(baseline);canceled.choose(next);canceled.dismiss();
    check(canceled.selected()==baseline);check(canceled.beginApply()==null);check(!canceled.choose(next));
    ThemeChoiceDraft stale=new ThemeChoiceDraft(baseline);stale.choose(next);stale.beginApply();stale.dismiss();
    check(!stale.complete(true));check(stale.selected()==baseline);
    check(new ThemeChoiceDraft(baseline).selected()==baseline); // distinct dialog, no global preview
   }
  }
  check(new ThemeChoiceDraft(null).selected()==ThemePalette.Theme.BRAND);
  check(ThemeChoiceDraft.swatch(ThemePalette.select(ThemePalette.Theme.GRAPHITE))==0xffff6b0c);
  System.out.println("PASS "+n+" theme chooser lifecycle, retry, cancellation and exact swatch assertions");
 }
}
