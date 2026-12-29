package org.microcore.genesis.lab;
import java.io.*;
import java.util.*;
/** Read-only, bounded live sampling. Explicit start/stop; no background service. */
final class ObdLive {
 interface Clock {long millis();}
 interface Pause {void sleep(long ms)throws InterruptedException;}
 interface Observer {void started(String protocol,Set<ObdTelemetry.Channel> supported);void sample(ObdTelemetry.Channel channel,ObdTelemetry telemetry);}
 static final long MAX_MS=120_000, PERIOD_MS=1000;
 static final int MAX_ROUNDS=120;
 final ObdTelemetry telemetry=new ObdTelemetry();
 static final class Outcome {final ObdPilot.Kind kind;final String message;Outcome(ObdPilot.Kind k,String m){kind=k;message=m;}}
 Outcome run(ObdScan.Factory factory,ObdScan.Cancel cancel,Clock clock,Pause pause,Observer ui){
  ObdScan.Link l=null;Outcome result;
  try{
   if(cancel.cancelled())return new Outcome(ObdPilot.Kind.CANCELLED,"Остановлено");
   l=factory.open();l.connect();result=poll(l,cancel,clock,pause,ui);
  }catch(SecurityException e){result=new Outcome(ObdPilot.Kind.DENIED,"Нет разрешения Bluetooth");}
   catch(java.net.SocketTimeoutException e){result=new Outcome(ObdPilot.Kind.TIMEOUT,"Таймаут адаптера");}
   catch(IOException e){result=new Outcome(ObdPilot.Kind.CONNECTION,"Связь прервана");}
   catch(InterruptedException e){Thread.currentThread().interrupt();result=new Outcome(ObdPilot.Kind.CANCELLED,"Остановлено");}
   catch(RuntimeException e){result=new Outcome(ObdPilot.Kind.PARSE,"Ответ не подтверждён");}
  if(l!=null)try{l.close();}catch(IOException|RuntimeException e){return new Outcome(ObdPilot.Kind.DENIED,"Закрытие соединения не подтверждено");}
  return cancel.cancelled()?new Outcome(ObdPilot.Kind.CANCELLED,"Остановлено"):result;
 }
 private Outcome poll(ObdScan.Link l,ObdScan.Cancel cancel,Clock clock,Pause pause,Observer ui)throws IOException,InterruptedException{
  if(cancel.cancelled())return new Outcome(ObdPilot.Kind.CANCELLED,"Остановлено");
  String reset=l.read(ElmWire.Cmd.RESET_ADAPTER);
  if(ElmWire.classify(reset)!=ObdPilot.Kind.OK||reset.length()>160)return new Outcome(ObdPilot.Kind.CONNECTION,"Адаптер не ответил");
  for(ElmWire.Cmd c:new ElmWire.Cmd[]{ElmWire.Cmd.NO_ECHO,ElmWire.Cmd.NO_LINEFEEDS,ElmWire.Cmd.SPACES,ElmWire.Cmd.NO_HEADERS,ElmWire.Cmd.MEMORY_OFF,ElmWire.Cmd.AUTO_PROTOCOL}){
   if(cancel.cancelled())return new Outcome(ObdPilot.Kind.CANCELLED,"Остановлено");
   if(!ElmWire.setupOk(c,l.read(c)))return new Outcome(ObdPilot.Kind.CONNECTION,"Адаптер не принял автоматическую настройку");
  }
  if(cancel.cancelled())return new Outcome(ObdPilot.Kind.CANCELLED,"Остановлено");
  String mask=l.read(ElmWire.Cmd.SUPPORTED);ObdPilot.Kind k=ElmWire.classify(mask);if(k!=ObdPilot.Kind.OK)return new Outcome(k,"ЭБУ не подтвердил PID");
  int[] low=ObdDecode.frame(mask,0x41,0,6);
  if((low[2]|low[3]|low[4]|low[5])==0)return new Outcome(ObdPilot.Kind.UNSUPPORTED,"ЭБУ не подтвердил поддерживаемые PID");
  if(cancel.cancelled())return new Outcome(ObdPilot.Kind.CANCELLED,"Остановлено");
  String protocol=l.read(ElmWire.Cmd.DESCRIBE_PROTOCOL);
  if(cancel.cancelled())return new Outcome(ObdPilot.Kind.CANCELLED,"Остановлено");
  if(ElmWire.confirmedProtocol(protocol,l.read(ElmWire.Cmd.PROTOCOL_NUMBER))==0)return new Outcome(ObdPilot.Kind.PARSE,"Описание и номер протокола ELM не подтверждены");
  if(cancel.cancelled())return new Outcome(ObdPilot.Kind.CANCELLED,"Остановлено");
  EnumSet<ObdTelemetry.Channel> supported=EnumSet.noneOf(ObdTelemetry.Channel.class);
  if(ObdDecode.supports(low,4))supported.add(ObdTelemetry.Channel.LOAD);
  if(ObdDecode.supports(low,5))supported.add(ObdTelemetry.Channel.COOLANT);
  if(ObdDecode.supports(low,12))supported.add(ObdTelemetry.Channel.RPM);
  if(ObdDecode.supports(low,13))supported.add(ObdTelemetry.Channel.SPEED);
  // 0x42 is in third PID mask. Query extension only when previous mask advertises it.
  if(ObdDecode.supports(low,0x20)&&!cancel.cancelled()){
   String middle=l.read(ElmWire.Cmd.SUPPORTED_21_40);
   if(ElmWire.classify(middle)==ObdPilot.Kind.OK){
    try{int[] m=ObdDecode.frame(middle,0x41,0x20,6);
     if(ObdDecode.supports(m,0x40)&&!cancel.cancelled()){
      String upper=l.read(ElmWire.Cmd.SUPPORTED_41_60);
      if(ElmWire.classify(upper)==ObdPilot.Kind.OK&&ObdDecode.supports(ObdDecode.frame(upper,0x41,0x40,6),0x42))supported.add(ObdTelemetry.Channel.VOLTAGE);
     }
    }catch(IllegalArgumentException ignored){/* An unconfirmed extension is not advertised as available. */}
   }
  }
  if(cancel.cancelled())return new Outcome(ObdPilot.Kind.CANCELLED,"Остановлено");
  if(supported.isEmpty())return new Outcome(ObdPilot.Kind.UNSUPPORTED,"ЭБУ не подтвердил параметры графиков");
  ui.started(protocol,Collections.unmodifiableSet(EnumSet.copyOf(supported)));
  long start=clock.millis();int rounds=0;int transportFailures=0;int validSamples=0;
  while(!cancel.cancelled()&&rounds++<MAX_ROUNDS&&clock.millis()-start<MAX_MS){
   long cycle=clock.millis();
   for(ObdTelemetry.Channel c:supported){
    if(cancel.cancelled()||clock.millis()-start>=MAX_MS)break;
    ObdDecode.Decoded d=ObdDecode.pid(command(c),l.read(command(c)),false);
    Double value=null;if(d.kind==ObdPilot.Kind.OK)try{value=Double.parseDouble(d.value);}catch(NumberFormatException ignored){}
    long ms=clock.millis()-start;List<ObdTelemetry.Sample> before=telemetry.snapshot(c);if(!before.isEmpty())ms=Math.max(ms,before.get(before.size()-1).ms+1);
    if(cancel.cancelled())break;
    telemetry.append(c,ms,value,d.kind);if(value!=null&&Double.isFinite(value)&&d.kind==ObdPilot.Kind.OK)validSamples++;ui.sample(c,telemetry);
    if(d.kind==ObdPilot.Kind.CONNECTION||d.kind==ObdPilot.Kind.TIMEOUT){if(++transportFailures>=2)return new Outcome(d.kind,"Связь прервана; остановлено");}else transportFailures=0;
   }
   long delay=PERIOD_MS-(clock.millis()-cycle);if(delay>0&&!cancel.cancelled())pause.sleep(delay);
  }
  if(cancel.cancelled())return new Outcome(ObdPilot.Kind.CANCELLED,"Остановлено");
  return validSamples==0?new Outcome(ObdPilot.Kind.NO_DATA,"Измерение завершено: подтверждённых показаний нет"):new Outcome(ObdPilot.Kind.OK,"Измерение завершено · подтверждённых показаний: "+validSamples);
 }
 static ElmWire.Cmd command(ObdTelemetry.Channel c){switch(c){case RPM:return ElmWire.Cmd.RPM;case SPEED:return ElmWire.Cmd.SPEED;case COOLANT:return ElmWire.Cmd.COOLANT;case LOAD:return ElmWire.Cmd.LOAD;case VOLTAGE:return ElmWire.Cmd.MODULE_VOLTAGE;default:throw new IllegalArgumentException("channel");}}
}
