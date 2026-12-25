package org.microcore.genesis.lab;
import java.time.LocalDate;
/** Counts only known, owner-entered local objects/reminders. Not live order status. */
final class WorldSummary {
 final int objects,due,planned,withoutReminder;final Integer inWork=null;
 private WorldSummary(int objects,int due,int planned,int withoutReminder){this.objects=objects;this.due=due;this.planned=planned;this.withoutReminder=withoutReminder;}
 static WorldSummary of(WorldRegistry registry,String category,LocalDate today){
  if(!WorldRegistry.validCategory(category)||today==null)throw new IllegalArgumentException("category/date");int n=0,d=0,p=0,u=0;
  for(WorldRegistry.Item item:registry.items)if(category.equals(item.category)){n++;if(item.reminder==null)u++;else if(LocalDate.parse(item.reminder.day).compareTo(today)<=0)d++;else p++;}
  return new WorldSummary(n,d,p,u);
 }
}
