package org.microcore.genesis.lab;
import java.util.*;
final class VisualPreferenceStateTest {
 static int n; static void check(boolean b){if(!b)throw new AssertionError(n);n++;}
 static class Fake implements VisualPreferenceState.Backend{
  final Map<String,Object> memory=new HashMap<>(),disk=new HashMap<>();
  int writes;boolean fail,throwAfter,unavailable;
  public String read(String key){if(unavailable)throw new IllegalStateException();return (String)memory.get(key);}
  public boolean write(String k,String v){writes++;memory.put(k,v);if(throwAfter)throw new IllegalStateException();if(fail)return false;disk.putAll(memory);return true;}
  public boolean writeSetup(String t,String f,String r){writes++;memory.put("theme",t);memory.put("body_font",f);memory.put("first_setup_role_v1",r);if(throwAfter)throw new IllegalStateException();if(fail)return false;disk.putAll(memory);return true;}
  Fake reopen(){Fake f=new Fake();f.memory.putAll(disk);f.disk.putAll(disk);return f;}
 }
 public static void main(String[] a){
  for(ThemePalette.Theme t:ThemePalette.Theme.values())for(BodyFont f:BodyFont.values()){
   Fake b=new Fake();VisualPreferenceState s=new VisualPreferenceState();
   check(s.theme(b)==ThemePalette.Theme.BRAND&&s.font(b)==BodyFont.IBM_PLEX&&b.writes==0);
   check(s.selectTheme(b,t)==(t==ThemePalette.Theme.BRAND?VisualPreferenceState.Result.UNCHANGED:VisualPreferenceState.Result.SAVED));
   check(s.selectFont(b,f)==(f==BodyFont.IBM_PLEX?VisualPreferenceState.Result.UNCHANGED:VisualPreferenceState.Result.SAVED));
   int w=b.writes;check(s.selectTheme(b,t)==VisualPreferenceState.Result.UNCHANGED&&s.selectFont(b,f)==VisualPreferenceState.Result.UNCHANGED&&b.writes==w);
   VisualPreferenceState re=new VisualPreferenceState();Fake reopened=b.reopen();check(re.theme(reopened)==t&&re.font(reopened)==f);
   ThemePalette.Theme other=t==ThemePalette.Theme.GRAPHITE?ThemePalette.Theme.BRAND:ThemePalette.Theme.GRAPHITE;
   b.fail=true;check(s.selectTheme(b,other)==VisualPreferenceState.Result.FAILED);
   check(b.memory.get("theme").equals(other.name())&&s.theme(b)==t);
   b.fail=false;check(s.selectTheme(b,other)==VisualPreferenceState.Result.FAILED&&s.selectTheme(b,t)==VisualPreferenceState.Result.FAILED);
   check(s.selectFont(b,BodyFont.INTER)==VisualPreferenceState.Result.FAILED&&b.writes==w+1&&s.font(b)==f);
   reopened=b.reopen();re=new VisualPreferenceState();check(re.theme(reopened)==t&&re.font(reopened)==f);
  }
  Fake b=new Fake();VisualPreferenceState s=new VisualPreferenceState();b.throwAfter=true;
  check(s.selectFont(b,BodyFont.INTER)==VisualPreferenceState.Result.FAILED&&s.font(b)==BodyFont.IBM_PLEX);
  b.throwAfter=false;check(s.selectTheme(b,ThemePalette.Theme.CERAMIC)==VisualPreferenceState.Result.FAILED&&b.writes==1);
  Fake bad=new Fake();bad.memory.put("theme",42);bad.memory.put("body_font","not-a-font");s=new VisualPreferenceState();
  check(s.theme(bad)==ThemePalette.Theme.BRAND&&s.font(bad)==BodyFont.IBM_PLEX);
  check(s.selectTheme(bad,ThemePalette.Theme.GRAPHITE)==VisualPreferenceState.Result.SAVED);
  Fake unavailable=new Fake();unavailable.unavailable=true;s=new VisualPreferenceState();
  check(s.selectTheme(unavailable,ThemePalette.Theme.GRAPHITE)==VisualPreferenceState.Result.FAILED&&unavailable.writes==0);
  System.out.println("PASS "+n+" confirmed appearance preference cases incl failed writes changing memory and cross-key latch");
 }
}
