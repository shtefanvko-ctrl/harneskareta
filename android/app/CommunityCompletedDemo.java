package org.microcore.genesis.lab;
import java.util.*;
import org.json.*;
/** Explicit local demo receipt, story and single client review; no public feed mutation or rating. */
final class CommunityCompletedDemo {
 static final int MAX=12;
 static final class Entry {
  final String id,work,car;final boolean story,liked;final int stars;final String review;
  Entry(String id,String w,String c,boolean story,boolean liked,int stars,String review){this.id=id;work=w;car=c;this.story=story;this.liked=liked;this.stars=stars;this.review=review;}
 }
 private final LinkedHashMap<String,Entry> entries=new LinkedHashMap<>();
 private static boolean text(String s,int max){return s!=null&&!s.trim().isEmpty()&&s.length()<=max&&!s.matches("(?s).*[\\p{Cc}\\p{Cf}].*");}
 private static boolean validId(String id){return id!=null&&id.matches("DEMO-(0[1-9]|1[012])");}
 Entry get(String id){return entries.get(id);}
 List<Entry> entries(){return Collections.unmodifiableList(new ArrayList<>(entries.values()));}
 boolean completion(int role,String id,String work,String car,boolean receiptProven){
  if(role!=RoleWorkspacePreview.CLIENT||!receiptProven||!validId(id)||!text(work,120)||!text(car,80))return false;Entry old=get(id);if(old!=null)return old.work.equals(work)&&old.car.equals(car);if(entries.size()>=MAX)return false;entries.put(id,new Entry(id,work,car,false,false,0,""));return true;
 }
 boolean story(int role,String id){Entry e=get(id);if(e==null||e.story||(role!=RoleWorkspacePreview.CLIENT&&role!=RoleWorkspacePreview.MASTER))return false;entries.put(id,new Entry(id,e.work,e.car,true,false,e.stars,e.review));return true;}
 boolean review(int role,String id,int stars,String comment){Entry e=get(id);String s=comment==null?"":comment.trim();if(role!=RoleWorkspacePreview.CLIENT||e==null||e.stars!=0||stars<1||stars>5||s.length()>160||s.matches("(?s).*[\\p{Cc}\\p{Cf}].*"))return false;entries.put(id,new Entry(id,e.work,e.car,e.story,e.liked,stars,s));return true;}
 boolean like(String id){Entry e=get(id);if(e==null||!e.story)return false;entries.put(id,new Entry(id,e.work,e.car,e.story,!e.liked,e.stars,e.review));return true;}
 int reviewCount(){int n=0;for(Entry e:entries.values())if(e.stars>0)n++;return n;}
 double average(){int n=reviewCount(),sum=0;for(Entry e:entries.values())sum+=e.stars;return n==0?0:(double)sum/n;}
 String encode(){try{JSONArray a=new JSONArray();for(Entry e:entries.values())a.put(new JSONObject().put("id",e.id).put("work",e.work).put("car",e.car).put("story",e.story).put("liked",e.liked).put("stars",e.stars).put("review",e.review));return new JSONObject().put("version",1).put("entries",a).toString();}catch(JSONException ex){throw new IllegalStateException(ex);}}
 static CommunityCompletedDemo read(String raw){
  if(raw==null)return new CommunityCompletedDemo();if(raw.length()>32768)return null;
  try{JSONObject obj=new JSONObject(raw);if(obj.getInt("version")!=1)return null;JSONArray a=obj.getJSONArray("entries");if(a.length()>MAX)return null;CommunityCompletedDemo m=new CommunityCompletedDemo();
   for(int i=0;i<a.length();i++){JSONObject o=a.getJSONObject(i);String id=o.getString("id"),work=o.getString("work"),car=o.getString("car"),review=o.getString("review");boolean story=o.getBoolean("story"),liked=o.getBoolean("liked");int stars=o.getInt("stars");
    if(m.get(id)!=null||!validId(id)||!text(work,120)||!text(car,80)||stars<0||stars>5||review.length()>160||review.matches("(?s).*[\\p{Cc}\\p{Cf}].*")||stars==0&&!review.isEmpty()||liked&&!story)return null;
    m.entries.put(id,new Entry(id,work,car,story,liked,stars,review));}return m;
  }catch(Exception invalid){return null;}
 }
}
