package org.microcore.genesis.lab;
final class MasterExchangeDemoTest{
 static void legacy(org.json.JSONObject o,int version)throws org.json.JSONException{org.json.JSONArray now=o.getJSONArray("master"),old=new org.json.JSONArray();int n=MasterExchangeDemo.REQUESTS.length,base=n*12+7;for(int i=0;i<72;i++)old.put(now.getInt(i));for(int i=0;i<7;i++)old.put(now.getInt(n*12+i));if(version>=4)for(int i=0;i<30;i++)old.put(now.getInt(base+i));if(version>=6)for(int i=0;i<6;i++)old.put(now.getInt(base+n*5+i));o.put("master",old);org.json.JSONArray notes=o.getJSONArray("notes");while(notes.length()>6)notes.remove(notes.length()-1);}
 static void must(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  MasterExchangeDemo m=new MasterExchangeDemo();
  must(m.peak(1,true)==6&&m.peak(1,false)==2&&m.pending(1)==2);
  must(!m.fits(new MasterExchangeDemo.Slot(1,660,60,1,1000),-1));
  must(m.accept("DEMO-07"));must(!m.accept("DEMO-07"));must(m.pending(1)==1&&m.held("DEMO-07")!=null);
  must(m.accept("DEMO-08"));must(!m.decline("DEMO-08"));
  MasterExchangeDemo.Slot move=new MasterExchangeDemo.Slot(2,720,90,1,15000);
  must(m.move("DEMO-07",move,"Новый учебный интервал"));must(m.held("DEMO-07").day==1&&m.proposal("DEMO-07").day==2);
  must(!m.transition("DEMO-07",1,MasterExchangeDemo.WORKING,1));
  must(m.transition("DEMO-08",1,MasterExchangeDemo.WORKING,1));must(m.transition("DEMO-08",1,MasterExchangeDemo.PAUSED,1));must(m.transition("DEMO-08",1,MasterExchangeDemo.WORKING,1));must(m.transition("DEMO-08",1,MasterExchangeDemo.READY,1));must(!m.transition("DEMO-08",1,MasterExchangeDemo.CLOSED,1));
  must(!m.offer("DEMO-09",new MasterExchangeDemo.Slot(1,660,120,2,12000))); // two confirmed master orders overlap
  must(m.offer("DEMO-09",new MasterExchangeDemo.Slot(2,840,120,2,12000),"Диагностика"));must(m.held("DEMO-09")==null&&!m.accept("DEMO-09"));
  must(m.peak(2,true)==1&&m.pending(2)==3);
  MasterExchangeDemo restored=new MasterExchangeDemo(m.snapshot());must(java.util.Arrays.equals(m.snapshot(),restored.snapshot()));restored.restoreNotes(m.notesSnapshot());must(restored.note("DEMO-07").equals("Новый учебный интервал")&&restored.note("DEMO-09").equals("Диагностика"));
  must(restored.jobs(1,1).size()==4&&restored.requests(1,MasterExchangeDemo.ANSWERS).size()==3);
  for(int day=-1;day<=4;day++)for(int start=0;start<1440;start+=15)for(int dur=15;dur<=240;dur+=15)for(int points=1;points<=3;points++){
    MasterExchangeDemo.Slot s=new MasterExchangeDemo.Slot(day,start,dur,points,1500);
    boolean expected=s.valid();if(expected)for(int min=s.start;min<s.end();min++){int p=points,n=1;for(MasterExchangeDemo.Slot a:restored.occupied(day,-1))if(a.start<=min&&min<a.end()){p+=a.points;n++;}if(p>6||n>2){expected=false;break;}}
    must(restored.fits(s,-1)==expected);
  }
  MasterExchangeDemo c=new MasterExchangeDemo();
  must(c.accept("DEMO-07"));MasterExchangeDemo.Slot old=c.held("DEMO-07");
  must(c.move("DEMO-07",new MasterExchangeDemo.Slot(3,600,90,1,15000),"Перенос"));
  must(c.offer("DEMO-09",new MasterExchangeDemo.Slot(3,600,120,2,19000),"Диагностика"));
  must(c.offer("DEMO-10",new MasterExchangeDemo.Slot(3,600,60,1,10000)));
  must(c.peak(3,true)==0&&c.awaitingClient().size()==3);
  must(c.clientDecision("DEMO-09",true)&&c.clientDecision("DEMO-10",true));
  must(c.peak(3,true)==3&&c.peak(3,false)==2&&c.held("DEMO-09").price==19000);
  must(!c.clientDecision("DEMO-07",true)&&c.held("DEMO-07")==old&&c.proposal("DEMO-07")!=null);
  must(c.clientDecision("DEMO-07",false)&&c.state("DEMO-07")==MasterExchangeDemo.ACCEPTED&&c.held("DEMO-07")==old);
  must(c.move("DEMO-07",new MasterExchangeDemo.Slot(2,780,90,1,15000)));
  must(c.clientDecision("DEMO-07",true)&&c.held("DEMO-07").day==2);
  must(c.move("DEMO-09",new MasterExchangeDemo.Slot(4,780,120,2,19000)));
  must(c.withdraw("DEMO-09")&&c.held("DEMO-09").day==3);
  must(c.offer("DEMO-11",new MasterExchangeDemo.Slot(4,600,90,1,15000)));
  must(c.withdraw("DEMO-11")&&c.state("DEMO-11")==MasterExchangeDemo.NEW&&c.held("DEMO-11")==null);
  must(c.offer("DEMO-11",new MasterExchangeDemo.Slot(4,600,90,1,15000)));
  must(c.clientDecision("DEMO-11",false)&&c.state("DEMO-11")==MasterExchangeDemo.DECLINED&&c.held("DEMO-11")==null);
  must(java.util.Arrays.equals(c.snapshot(),new MasterExchangeDemo(c.snapshot()).snapshot()));
  must(!c.clientDecision("DEMO-11",true)&&!c.withdraw("DEMO-11"));
  MasterExchangeDemo draft=new MasterExchangeDemo();
  must(!draft.hasDraft()&&draft.request("DEMO-12")==null&&!draft.offer("DEMO-12",new MasterExchangeDemo.Slot(4,600,90,1,10000)));
  must(!draft.createDraft("bad\ncontrol","car",4,600)&&!draft.createDraft("","car",4,600)&&!draft.createDraft("test","car",-1,600));
  must(draft.createDraft("Диагностика по заявке","Учебный автомобиль",4,600));
  must(!draft.createDraft("Перезаписать","car",4,600)&&draft.requests(4,MasterExchangeDemo.OPEN).size()==1);
  must(!draft.accept("DEMO-12")&&draft.held("DEMO-12")==null);
  must(draft.offer("DEMO-12",new MasterExchangeDemo.Slot(4,600,120,2,18000),"Учебная диагностика"));
  must(draft.awaitingClient().size()==1&&draft.held("DEMO-12")==null);
  must(draft.clientDecision("DEMO-12",true)&&draft.job("DEMO-12",4,1)!=null&&draft.peak(4,true)==2);
  MasterExchangeDemo dr=new MasterExchangeDemo(draft.snapshot(),draft.draftSnapshot());must(java.util.Arrays.equals(draft.snapshot(),dr.snapshot())&&dr.request("DEMO-12").work.equals("Диагностика по заявке"));
  must(new MasterExchangeDemo(draft.snapshot(),null).request("DEMO-12")==null);
  must(!new MasterExchangeDemo.Slot(0,1430,60,1,1000).valid());
  System.out.println("PASS master exchange 27648 prospective intervals; draft to exchange, client approval, stale capacity rejection, move hold/release, withdraw, lifecycle, restore");
 }
}
