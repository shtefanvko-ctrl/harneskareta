package org.microcore.genesis.lab;
/** A local entry preference only; never an account role, capability or authority. */
final class FirstSetupFlow {
 static final int SELECT=-1,CLIENT=0,COUNT=4;
 static final String[] ROLES={"Клиент","Мастер","Автосервис","Магазин"};
 final int step,role;final ThemePalette.Theme theme;final BodyFont font;
 FirstSetupFlow(int step,int role,ThemePalette.Theme theme,BodyFont font){
  this.step=Math.max(1,Math.min(3,step));this.role=validRole(role)?role:CLIENT;
  this.theme=theme==null?ThemePalette.Theme.GRAPHITE:theme;this.font=font==null?BodyFont.IBM_PLEX:font;
 }
 static boolean validRole(int role){return role>=CLIENT&&role<COUNT;}
 FirstSetupFlow role(int r){return new FirstSetupFlow(step,r,theme,font);}
 FirstSetupFlow theme(ThemePalette.Theme t){return new FirstSetupFlow(step,role,t,font);}
 FirstSetupFlow font(BodyFont f){return new FirstSetupFlow(step,role,theme,f);}
 FirstSetupFlow next(){return new FirstSetupFlow(step+1,role,theme,font);}
 FirstSetupFlow back(){return new FirstSetupFlow(step-1,role,theme,font);}
 boolean ready(){return step==3;}
 static int savedRole(String s){if(s!=null)for(int r=CLIENT;r<COUNT;r++)if(Integer.toString(r).equals(s))return r;return SELECT;}
}
