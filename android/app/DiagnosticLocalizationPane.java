package org.microcore.genesis.lab;
import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.*;
import java.util.*;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Native schematic of *observed* code locations, not manufacturer engine geometry. */
final class DiagnosticLocalizationPane {
 static View create(Activity a,List<ObdScan.Code> observed,String carName){
  LinkedHashMap<String,EnumSet<ObdScan.DtcMode>> states=new LinkedHashMap<>();
  for(ObdScan.Code code:observed){
   EnumSet<ObdScan.DtcMode> modes=states.get(code.value);
   if(modes==null){modes=EnumSet.noneOf(ObdScan.DtcMode.class);states.put(code.value,modes);}
   modes.add(code.mode);
  }
  List<DiagnosticLocalization.Evidence> evidence=DiagnosticLocalization.interpret(states.keySet());
  LinearLayout root=new LinearLayout(a);root.setOrientation(LinearLayout.VERTICAL);pad(root,12,8);
  TextView title=label(a,"Условная карта ошибок",20,INK,true);title.setAccessibilityHeading(true);add(root,title,4);
  if(carName!=null&&!carName.trim().isEmpty())add(root,label(a,"Выбранный автомобиль: "+carName,14,INK,false),4);
  add(root,label(a,DiagnosticLocalization.geometryNotice(),13,MUTED,false),4);
  add(root,label(a,"Сохранённый, ожидающий и постоянный коды показаны отдельно; сохранённый или постоянный код не всегда означает активную неисправность.",13,MUTED,false),4);
  if(evidence.isEmpty()){
   add(root,label(a,"Нет подтверждённых кодов для карты.",14,INK,false),8);return root;
  }
  LinearLayout banks=new LinearLayout(a);banks.setOrientation(LinearLayout.HORIZONTAL);
  for(int i=1;i<=2;i++){
   final int bank=i;List<DiagnosticLocalization.Evidence> rows=DiagnosticLocalization.forBank(evidence,bank);
   LinearLayout box=box(a,rows.isEmpty());add(box,label(a,"Bank "+bank+(rows.isEmpty()?" (если предусмотрен)":""),15,INK,true),0);
   if(rows.isEmpty())add(box,label(a,"Нет локализованного кода",12,MUTED,false),4);
   else for(DiagnosticLocalization.Evidence row:rows) add(box,codeButton(a,row,states.get(row.code)),4);
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(bank==1?0:dp(a,4),0,bank==1?dp(a,4):0,0);banks.addView(box,lp);
  }
  if(!DiagnosticLocalization.forBank(evidence,1).isEmpty()||!DiagnosticLocalization.forBank(evidence,2).isEmpty())add(root,banks,8);
  LinearLayout cylinders=box(a,false);add(cylinders,label(a,"Номера цилиндров · без привязки к банку",15,INK,true),0);
  boolean localized=false;for(DiagnosticLocalization.Evidence row:evidence)if(row.cylinder>0){localized=true;add(cylinders,codeButton(a,row,states.get(row.code)),5);}
  if(!localized)add(cylinders,label(a,"Номер цилиндра не подтверждён.",13,MUTED,false),4);
  add(root,cylinders,8);
  LinearLayout other=box(a,true);boolean rest=false;
  for(DiagnosticLocalization.Evidence row:evidence)if(row.bank==0&&row.cylinder==0){rest=true;add(other,codeButton(a,row,states.get(row.code)),4);}
  if(rest){add(root,label(a,"Остальные коды",15,INK,true),8);add(root,other,4);}
  List<DiagnosticHypotheses.Idea> ideas=DiagnosticHypotheses.assess(evidence);
  add(root,label(a,"Направления проверки",18,INK,true),12);
  add(root,label(a,DiagnosticHypotheses.notice(),13,MUTED,false),4);
  if(ideas.isEmpty())add(root,label(a,"Для этой комбинации открывайте справочник кодов; проверенной связи нет.",13,MUTED,false),4);
  for(DiagnosticHypotheses.Idea i:ideas){
   LinearLayout box=box(a,true);
   add(box,label(a,i.level==DiagnosticHypotheses.Level.INSUFFICIENT?"Недостаточно данных":"Возможная причина",13,MUTED,true),0);
   add(box,label(a,i.scope+" · "+i.title,15,INK,true),4);
   add(box,label(a,i.basis,14,INK,false),4);
   add(box,label(a,"Что нужно подтвердить: "+i.needed,13,MUTED,false),4);
   add(box,label(a,"Источник: OBDex "+i.sourceCode,12,MUTED,false),4);
   add(root,box,6);
  }
  return root;
 }
 private static LinearLayout box(Activity a,boolean neutral){
  LinearLayout b=new LinearLayout(a);b.setOrientation(LinearLayout.VERTICAL);pad(b,10,8);surface(b,PAPER,12,neutral?BORDER:ACCENT,false);return b;
 }
 private static View codeButton(Activity a,DiagnosticLocalization.Evidence row,Set<ObdScan.DtcMode> modes){
  StringBuilder stateText=new StringBuilder();if(modes!=null)for(ObdScan.DtcMode m:modes){if(stateText.length()>0)stateText.append(" / ");stateText.append(m.title);}
  String status=stateText.toString();
  TextView b=label(a,row.code+" · "+row.meaning+"\n"+status,13,INK,true);
  b.setMinHeight(dp(a,48));b.setPadding(dp(a,8),dp(a,6),dp(a,8),dp(a,6));b.setFocusable(true);b.setClickable(true);surface(b,PAPER,8,BORDER,false);
  b.setContentDescription(row.code+" "+row.meaning+". "+status+". Открыть справочник");
  b.setOnClickListener(v->{Intent i=new Intent(a,DtcReferenceActivity.class);i.putExtra("query",row.code);a.startActivity(i);});return b;
 }
}
