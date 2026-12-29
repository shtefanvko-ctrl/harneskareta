package org.microcore.genesis.lab;
import java.io.*;
import java.util.*;
/** Bounded pilot scan, one adapter connection at a time, automatic standard protocol. */
final class ObdScan {
 interface Link extends AutoCloseable {void connect()throws IOException;String read(ElmWire.Cmd c)throws IOException;void close()throws IOException;}
 interface Factory {Link open()throws IOException;}
 interface Cancel {boolean cancelled();}
 enum DtcMode { CURRENT("Сохранённый (03)"), PENDING("Ожидающий (07)"), PERMANENT("Постоянный (0A)");
  final String title; DtcMode(String title){this.title=title;}
 }
 static final class Code {
  final String value; final DtcMode mode;
  Code(String value,DtcMode mode){if(value==null||!value.matches("[PBCU][0-3][0-9A-F]{3}"))throw new IllegalArgumentException("DTC");this.value=value;this.mode=Objects.requireNonNull(mode);}
 }
 static final class Report {
  final ObdPilot.Kind status; final String protocol,details;final List<Code> codes;
  Report(ObdPilot.Kind s,String p,String d){this(s,p,d,Collections.emptyList());}
  Report(ObdPilot.Kind s,String p,String d,List<Code> observed){
   status=s;protocol=p;details=d;
   codes=Collections.unmodifiableList(new ArrayList<>(s==ObdPilot.Kind.OK?observed:Collections.emptyList()));
  }
 }
 static Report run(Factory factory,Cancel cancel){
  Report primary=once(factory,cancel,false);
  if(!cancel.cancelled()&&(primary.status==ObdPilot.Kind.CONNECTION||primary.status==ObdPilot.Kind.TIMEOUT))
   return once(factory,cancel,true);
  return primary;
 }
 private static Report once(Factory f,Cancel cancel,boolean reserve){
  Link link=null;Report result;boolean socketConnected=false;
  if(cancel.cancelled())return new Report(ObdPilot.Kind.CANCELLED,"","Отменено");
  try{
   link=f.open();link.connect();socketConnected=true;result=read(link,cancel,reserve);
  }catch(SecurityException e){result=new Report(ObdPilot.Kind.DENIED,"","Нет разрешения Bluetooth");}
   catch(java.net.SocketTimeoutException e){result=new Report(ObdPilot.Kind.TIMEOUT,"",socketConnected?"Bluetooth соединён, но адаптер/ЭБУ не ответил вовремя":"Bluetooth SPP: истекло время подключения");}
   catch(IOException e){result=new Report(link==null?ObdPilot.Kind.DENIED:ObdPilot.Kind.CONNECTION,"",link==null?"Не удалось открыть сопряжённый Bluetooth Classic SPP":socketConnected?"Bluetooth был соединён, обмен с ELM/ЭБУ прервался":"Не удалось установить Bluetooth Classic SPP");}
   catch(RuntimeException e){result=new Report(ObdPilot.Kind.PARSE,"","Не удалось разобрать ответ");}
  if(link!=null)try{link.close();}catch(IOException|RuntimeException e){return new Report(ObdPilot.Kind.DENIED,"","Не подтверждено закрытие адаптера. Повтор отключён.");}
  return cancel.cancelled()?new Report(ObdPilot.Kind.CANCELLED,"","Отменено"):result;
 }
 private static Report read(Link l,Cancel cancel,boolean reserve)throws IOException{
  if(cancel.cancelled())return new Report(ObdPilot.Kind.CANCELLED,"","Отменено");
  String reset=l.read(ElmWire.Cmd.RESET_ADAPTER);
  if(ElmWire.classify(reset)!=ObdPilot.Kind.OK||reset.length()>160)return new Report(ObdPilot.Kind.CONNECTION,"","Адаптер не ответил на инициализацию");
  for(ElmWire.Cmd c:new ElmWire.Cmd[]{ElmWire.Cmd.NO_ECHO,ElmWire.Cmd.NO_LINEFEEDS,ElmWire.Cmd.SPACES,ElmWire.Cmd.NO_HEADERS,ElmWire.Cmd.MEMORY_OFF,ElmWire.Cmd.AUTO_PROTOCOL}){
   if(cancel.cancelled())return new Report(ObdPilot.Kind.CANCELLED,"","Отменено");
   if(!ElmWire.setupOk(c,l.read(c)))return new Report(ObdPilot.Kind.CONNECTION,"","Адаптер не принял автоматическую настройку");
  }
  if(cancel.cancelled())return new Report(ObdPilot.Kind.CANCELLED,"","Отменено");
  String mask=l.read(ElmWire.Cmd.SUPPORTED);ObdPilot.Kind k=ElmWire.classify(mask);
  if(k!=ObdPilot.Kind.OK)return new Report(k,"","ЭБУ не подтвердил доступные параметры");
  int[] supported;try{supported=ObdDecode.frame(mask,0x41,0,6);}catch(RuntimeException e){return new Report(ObdPilot.Kind.PARSE,"","Не удалось разобрать список поддерживаемых PID");}
  if((supported[2]|supported[3]|supported[4]|supported[5])==0)return new Report(ObdPilot.Kind.UNSUPPORTED,"","ЭБУ не подтвердил поддерживаемые PID");
  if(cancel.cancelled())return new Report(ObdPilot.Kind.CANCELLED,"","Отменено");
  String protocol=l.read(ElmWire.Cmd.DESCRIBE_PROTOCOL);
  if(cancel.cancelled())return new Report(ObdPilot.Kind.CANCELLED,"","Отменено");
  int protocolNumber=ElmWire.confirmedProtocol(protocol,l.read(ElmWire.Cmd.PROTOCOL_NUMBER));
  if(protocolNumber==0)return new Report(ObdPilot.Kind.PARSE,"","Описание и номер протокола ELM не подтверждены");
  boolean can=protocolNumber>=6;
  StringBuilder out=new StringBuilder("Протокол: "+protocol+"\n");
  out.append(reserve?"Повторный сеанс, резервный декодер\n":"Автоматический сеанс\n");
  List<Code> observed=new ArrayList<>();
  out.append("\nОшибки двигателя (OBD-II)\n");
  for(ElmWire.Cmd c:new ElmWire.Cmd[]{ElmWire.Cmd.CURRENT,ElmWire.Cmd.PENDING,ElmWire.Cmd.PERMANENT}){
    if(cancel.cancelled())return new Report(ObdPilot.Kind.CANCELLED,protocol,"Отменено");
    ObdDecode.Decoded d=ObdDecode.dtcs(c,l.read(c),can,reserve);
    DtcMode mode=c==ElmWire.Cmd.CURRENT?DtcMode.CURRENT:c==ElmWire.Cmd.PENDING?DtcMode.PENDING:DtcMode.PERMANENT;
    if(d.kind==ObdPilot.Kind.OK&&!d.value.isEmpty()){
     Set<String> unique=new LinkedHashSet<>();
     for(String code:d.value.split(",\\s*"))if(code.matches("[PBCU][0-3][0-9A-F]{3}")&&unique.add(code))observed.add(new Code(code,mode));
    }
    append(out,c==ElmWire.Cmd.CURRENT?"Сохранённые (03)":c==ElmWire.Cmd.PENDING?"Ожидающие (07)":"Постоянные (0A)",d,"0 кодов в подтверждённом ответе");
   }
  out.append("\nПоказатели\n");
  for(ElmWire.Cmd c:new ElmWire.Cmd[]{ElmWire.Cmd.RPM,ElmWire.Cmd.SPEED,ElmWire.Cmd.COOLANT}){
   if(cancel.cancelled())return new Report(ObdPilot.Kind.CANCELLED,protocol,"Отменено");
   int pid=c==ElmWire.Cmd.RPM?12:c==ElmWire.Cmd.SPEED?13:5;
   String title=c==ElmWire.Cmd.RPM?"Обороты, об/мин":c==ElmWire.Cmd.SPEED?"Скорость, км/ч":"Охлаждающая жидкость, °C";
   if(!ObdDecode.supports(supported,pid)){out.append(title+": не поддерживается ЭБУ\n");continue;}
   append(out,title,ObdDecode.pid(c,l.read(c),reserve),"");
  }
  out.append("\nСтандартное чтение, не окончательный диагноз. ABS/SRS и марочные блоки не проверены.");
  return new Report(ObdPilot.Kind.OK,protocol,out.toString(),observed);
 }
 private static void append(StringBuilder out,String title,ObdDecode.Decoded d,String empty){
  out.append(title).append(": ");
  if(d.kind==ObdPilot.Kind.OK)out.append(d.value.isEmpty()?empty:d.value).append(" [").append(d.parser).append("]");
  else if(d.kind==ObdPilot.Kind.NO_DATA)out.append("нет данных от ЭБУ");
  else if(d.kind==ObdPilot.Kind.UNSUPPORTED)out.append("не поддерживается");
  else out.append("не удалось получить подтверждённый ответ");
  out.append('\n');
 }
}
