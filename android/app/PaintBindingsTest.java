package org.microcore.genesis.lab;
import java.util.*;
final class PaintBindingsTest {
 static int n;static void ok(boolean b){if(!b)throw new AssertionError(n);n++;}
 public static void main(String[] a){
  for(ThemePalette.Theme t:ThemePalette.Theme.values()){
   PaintBindings<List<String>> p=new PaintBindings<>();List<String> v=new ArrayList<>();
   p.bind("text",w->w.add("text:"+t),v);p.bind("background",w->w.add("background"),v);
   ok(v.equals(Arrays.asList("text:"+t,"background"))&&p.size()==2);
   p.bind("text",w->w.add("replacement"),v);v.clear();p.refresh(v);
   ok(v.equals(Arrays.asList("replacement","background")));
   p.clear("background");v.clear();p.refresh(v);ok(v.equals(Arrays.asList("replacement"))&&p.size()==1);
   PaintBindings<List<String>> q=new PaintBindings<>();v.clear();
   final boolean[] armed={false};
   q.bind("first",w->{w.add("first");if(armed[0]){q.clear("second");q.bind("third",x->x.add("third"),w);q.refresh(w);}},v);
   q.bind("second",w->w.add("second"),v);
   v.clear();armed[0]=true;q.refresh(v);
   ok(v.equals(Arrays.asList("first","third"))&&q.size()==2);
   // Explicit different view = no binding state or callbacks leak.
   PaintBindings<List<String>> other=new PaintBindings<>();v.clear();other.refresh(v);ok(v.isEmpty()&&other.size()==0);
   // A failed painter may propagate, but never permanently lock the registry.
   PaintBindings<List<String>> r=new PaintBindings<>();final boolean[] fail={false};
   r.bind("slot",w->{if(fail[0])throw new IllegalStateException();w.add("ok");},v);
   fail[0]=true;boolean thrown=false;try{r.refresh(v);}catch(IllegalStateException x){thrown=true;}
   ok(thrown);fail[0]=false;v.clear();r.refresh(v);ok(v.equals(Arrays.asList("ok")));
  }
  System.out.println("PASS "+n+" paint bindings replacement, clear, isolated views, reentrancy, failure recovery");
 }
}
