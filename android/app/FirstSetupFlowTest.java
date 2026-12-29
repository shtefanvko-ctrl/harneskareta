package org.microcore.genesis.lab;
final class FirstSetupFlowTest {
 static int n;static void ok(boolean b){if(!b)throw new AssertionError("setup "+n);n++;}
 public static void main(String[] args){
  for(int r=0;r<4;r++)for(ThemePalette.Theme t:ThemePalette.Theme.values())for(BodyFont f:BodyFont.values()){
   FirstSetupFlow start=new FirstSetupFlow(1,0,ThemePalette.Theme.GRAPHITE,BodyFont.IBM_PLEX).role(r),mid=start.next().theme(t),finish=mid.next().font(f);
   ok(start.step==1&&mid.step==2&&finish.ready()&&finish.role==r);
   ok(finish.back().back().step==1&&finish.back().back().role==r&&finish.back().font==f&&finish.theme==t);
   VisualPreferenceStateTest.Fake b=new VisualPreferenceStateTest.Fake();VisualPreferenceState v=new VisualPreferenceState();
   ok(v.setupRole(b)==-1&&b.writes==0);
   ok(v.completeSetup(b,mid)==VisualPreferenceState.Result.FAILED&&b.writes==0);
   ok(v.completeSetup(b,finish)==VisualPreferenceState.Result.SAVED&&b.writes==1&&b.disk.size()==3);
   ok(v.setupRole(b)==r&&v.theme(b)==t&&v.font(b)==f);
   VisualPreferenceState reopen=new VisualPreferenceState();VisualPreferenceStateTest.Fake disk=b.reopen();
   ok(reopen.setupRole(disk)==r&&reopen.theme(disk)==t&&reopen.font(disk)==f);
   ok(v.completeSetup(b,finish)==VisualPreferenceState.Result.UNCHANGED&&b.writes==1);
   ok(v.completeSetup(b,finish.role((r+1)%4))==VisualPreferenceState.Result.FAILED&&v.setupRole(b)==r);
  }
  for(boolean exception:new boolean[]{false,true}){
   VisualPreferenceStateTest.Fake b=new VisualPreferenceStateTest.Fake();b.fail=!exception;b.throwAfter=exception;VisualPreferenceState v=new VisualPreferenceState();
   FirstSetupFlow f=new FirstSetupFlow(3,2,ThemePalette.Theme.CERAMIC,BodyFont.GOLOS);
   ok(v.completeSetup(b,f)==VisualPreferenceState.Result.FAILED&&v.setupRole(b)==-1&&v.theme(b)==ThemePalette.Theme.BRAND&&v.font(b)==BodyFont.IBM_PLEX&&b.disk.isEmpty());
   b.fail=false;b.throwAfter=false;ok(v.selectFont(b,BodyFont.INTER)==VisualPreferenceState.Result.FAILED&&v.selectTheme(b,ThemePalette.Theme.GRAPHITE)==VisualPreferenceState.Result.FAILED&&v.completeSetup(b,f)==VisualPreferenceState.Result.FAILED&&b.writes==1);
  }
  for(String bad:new String[]{null,"-1","99"," 1","01","admin"})ok(FirstSetupFlow.savedRole(bad)==-1);
  ok(FirstSetupLayout.ROLE_CARD_HEIGHT==-2&&FirstSetupLayout.ROLE_MIN_HEIGHT==154&&FirstSetupLayout.columns(320,1)==1&&FirstSetupLayout.columns(360,1)==2&&FirstSetupLayout.columns(400,1.5f)==1);
  for(ThemePalette.Theme t:ThemePalette.Theme.values()){ThemePalette p=ThemePalette.select(t);ok(HomePalette.contrast(FirstSetupLayout.primary(p),FirstSetupLayout.primaryText(p))>=4.5);}
  System.out.println("PASS "+n+" local first setup role/theme/font, atomic commit, failure latch and layout");
 }
}
