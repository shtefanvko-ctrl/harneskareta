package org.microcore.genesis.lab;
final class ObdPilotTest {
 static int active,openedReserve;
 static ObdPilot.Driver driver(ObdPilot.Kind kind,boolean reserve,boolean closeFails){
  return ()->{if(active!=0)throw new AssertionError("overlapping connections");active++;if(reserve)openedReserve++;
   return new ObdPilot.Session(){public ObdPilot.Result read(ObdPilot.Read c){return new ObdPilot.Result(kind,kind==ObdPilot.Kind.OK?"P0133":"wrong");}
    public void close()throws Exception{if(closeFails)throw new java.io.IOException("close failed");active--;}};
  };
 }
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  for(ObdPilot.Kind kind:new ObdPilot.Kind[]{ObdPilot.Kind.NO_DATA,ObdPilot.Kind.UNSUPPORTED,ObdPilot.Kind.DENIED,ObdPilot.Kind.OK}){
   openedReserve=0;ObdPilot.Result r=new ObdPilot(driver(kind,false,false),driver(ObdPilot.Kind.OK,true,false)).read(ObdPilot.Read.CURRENT_DTCS,()->false);
   check(r.kind==kind&&openedReserve==0&&active==0);
   if(kind!=ObdPilot.Kind.OK)check(r.value.isEmpty());
  }
  for(ObdPilot.Kind kind:new ObdPilot.Kind[]{ObdPilot.Kind.PARSE,ObdPilot.Kind.TIMEOUT,ObdPilot.Kind.CONNECTION}){
   openedReserve=0;ObdPilot.Result r=new ObdPilot(driver(kind,false,false),driver(ObdPilot.Kind.OK,true,false)).read(ObdPilot.Read.CURRENT_DTCS,()->false);
   check(r.kind==ObdPilot.Kind.OK&&r.fallback&&openedReserve==1&&active==0);
  }
  openedReserve=0;ObdPilot.Result r=new ObdPilot(driver(ObdPilot.Kind.PARSE,false,true),driver(ObdPilot.Kind.OK,true,false)).read(ObdPilot.Read.CURRENT_DTCS,()->false);
  check(r.kind==ObdPilot.Kind.DENIED&&openedReserve==0);active=0;
  r=new ObdPilot(driver(ObdPilot.Kind.OK,false,false),driver(ObdPilot.Kind.OK,true,false)).read(ObdPilot.Read.CURRENT_DTCS,()->true);
  check(r.kind==ObdPilot.Kind.CANCELLED&&active==0&&openedReserve==0);
  openedReserve=0;
  r=new ObdPilot(()->{throw new java.io.IOException("unknown open state");},driver(ObdPilot.Kind.OK,true,false)).read(ObdPilot.Read.CURRENT_DTCS,()->false);
  check(r.kind==ObdPilot.Kind.DENIED&&openedReserve==0);
  r=new ObdPilot(()->{throw new ObdPilot.ReleasedOpenFailure("released");},driver(ObdPilot.Kind.OK,true,false)).read(ObdPilot.Read.CURRENT_DTCS,()->false);
  check(r.kind==ObdPilot.Kind.OK&&openedReserve==1&&active==0);
  System.out.println("ObdPilotTest PASS");
 }
}
