package org.microcore.genesis.lab;
import java.util.*;
/** Screen-space grouping only. Original indexes and coordinates are never changed. */
final class MapMarkerClusters {
 static final class Group {
  final double x,y;final int[] members;final int stores;
  Group(double x,double y,int[] members,int stores){this.x=x;this.y=y;this.members=members;this.stores=stores;}
  int size(){return members.length;}
 }
 static List<Group> group(double[] x,double[] y,boolean[] visible,boolean[] stores,double width,double height,double radius,int exclude){
  if(x==null||y==null||visible==null||stores==null||x.length!=y.length||x.length!=visible.length||x.length!=stores.length
   ||!Double.isFinite(width)||!Double.isFinite(height)||!Double.isFinite(radius)||width<=0||height<=0||radius<=0||radius>256)return Collections.emptyList();
  int n=x.length;int[] parent=new int[n];Arrays.fill(parent,-1);
  for(int i=0;i<n;i++)if(i!=exclude&&visible[i]&&Double.isFinite(x[i])&&Double.isFinite(y[i])&&x[i]>=0&&x[i]<=width&&y[i]>=0&&y[i]<=height)parent[i]=i;
  double sq=radius*radius;
  for(int i=0;i<n;i++)if(parent[i]>=0)for(int j=0;j<i;j++)if(parent[j]>=0){
   double dx=x[i]-x[j],dy=y[i]-y[j];if(dx*dx+dy*dy<=sq)join(parent,i,j);
  }
  LinkedHashMap<Integer,ArrayList<Integer>> sets=new LinkedHashMap<>();
  for(int i=0;i<n;i++)if(parent[i]>=0)sets.computeIfAbsent(root(parent,i),k->new ArrayList<>()).add(i);
  ArrayList<Group> result=new ArrayList<>();
  for(ArrayList<Integer> indices:sets.values())result.add(make(indices,x,y,stores));
  // Component means may land close even if all member pairs of two components
  // were separated. Merge visually colliding centers as well, never lose identity.
  boolean merged;
  do{merged=false;outer:for(int i=0;i<result.size();i++)for(int j=0;j<i;j++){
   Group a=result.get(i),b=result.get(j);double dx=a.x-b.x,dy=a.y-b.y;
   if(dx*dx+dy*dy<=sq){ArrayList<Integer> all=new ArrayList<>();for(int v:a.members)all.add(v);for(int v:b.members)all.add(v);Collections.sort(all);result.set(j,make(all,x,y,stores));result.remove(i);merged=true;break outer;}
  }}while(merged);
  return Collections.unmodifiableList(result);
 }
 private static Group make(List<Integer> indices,double[] x,double[] y,boolean[] stores){
  int[] members=new int[indices.size()];double sx=0,sy=0;int shops=0;for(int i=0;i<members.length;i++){int idx=indices.get(i);members[i]=idx;sx+=x[idx];sy+=y[idx];if(stores[idx])shops++;}
  return new Group(sx/members.length,sy/members.length,members,shops);
 }
 private static int root(int[] p,int i){while(p[i]!=i){p[i]=p[p[i]];i=p[i];}return i;}
 private static void join(int[] p,int a,int b){int r=root(p,a),s=root(p,b);if(r!=s)p[Math.max(r,s)]=Math.min(r,s);}
 static Group hit(List<Group> groups,double x,double y,double radius){
  if(groups==null||!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(radius)||radius<=0)return null;
  Group hit=null;double best=radius*radius;
  for(Group g:groups){double dx=x-g.x,dy=y-g.y,d=dx*dx+dy*dy;if(d<best||hit==null&&d==best){hit=g;best=d;}}
  return hit;
 }
 private MapMarkerClusters(){}
}
