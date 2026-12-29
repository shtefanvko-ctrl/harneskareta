package org.microcore.genesis.lab;
import java.util.*;
/** Return states must have an exact ordered local witness. Legacy snapshots may start mid-attempt. */
final class PartReturnHistory {
 static boolean hasReturns(RepairPartsDemo p){for(RepairPartsDemo.Entry e:p.entries())if(e.state==RepairPartsDemo.RETURN_REQUESTED||e.state==RepairPartsDemo.RETURNED)return true;return false;}
 static boolean valid(MasterExchangeDemo master,RepairPartsDemo parts,DemoChronology h,int version){
  if(version==8&&!hasReturns(parts))return false;
  Map<String,List<DemoChronology.Event>> history=new HashMap<>();
  for(DemoChronology.Event e:h.visible(RoleWorkspacePreview.SHOP,null)){
   String id=RepairPartsDemo.requestId(e.id,e.part,e.attempt);
   if(e.kind==DemoChronology.Kind.PART_RETURN_CONFIRM||e.kind==DemoChronology.Kind.PART_RETURN_REQUEST){
    RepairPartsDemo.Entry row=parts.find(id);
    if(version<8||row==null||row.state!=RepairPartsDemo.RETURN_REQUESTED&&row.state!=RepairPartsDemo.RETURNED)return false;
   }
   history.computeIfAbsent(id,k->new ArrayList<>()).add(e);
  }
  for(RepairPartsDemo.Entry row:parts.entries()){
   if(row.state!=RepairPartsDemo.RETURN_REQUESTED&&row.state!=RepairPartsDemo.RETURNED)continue;
   if(version<8)return false;
   List<DemoChronology.Event> events=history.get(row.id());if(events==null)return false;
   DemoChronology.Event prev=null;int requests=0,confirms=0;
   for(DemoChronology.Event e:events){
    if(e.qty!=row.qty||prev!=null&&(prev.to!=e.from||prev.priceAfter!=e.priceBefore)||confirms>0)return false;
    if(e.kind==DemoChronology.Kind.PART_RETURN_REQUEST){if(++requests!=1||e.priceAfter!=row.unitPrice)return false;}
    if(e.kind==DemoChronology.Kind.PART_RETURN_CONFIRM){if(requests!=1||++confirms!=1||e.priceAfter!=row.unitPrice)return false;}
    prev=e;
   }
   if(requests!=1||confirms!=(row.state==RepairPartsDemo.RETURNED?1:0)||prev==null||prev.to!=row.state)return false;
   if(row.state==RepairPartsDemo.RETURN_REQUESTED){MasterExchangeDemo.Job j=master.extraJob(row.repairId());if(j!=null&&(j.phase==MasterExchangeDemo.READY||j.phase==MasterExchangeDemo.CLOSED))return false;}
  }
  return true;
 }
}
