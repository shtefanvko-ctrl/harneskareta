package org.microcore.genesis.lab;

import org.json.*;
import java.util.*;

/** Offline administrative polygons. Coordinates are never stored or transmitted by this resolver. */
final class CityBoundary {
    static final class Result {final String city,region; Result(String city,String region){this.city=city;this.region=region;}}
    private final JSONArray cities,regions;
    CityBoundary(String json)throws JSONException{JSONObject o=new JSONObject(json);cities=o.getJSONArray("cities");regions=o.getJSONArray("regions");}
    static boolean valid(double lat,double lon,double accuracy){return Double.isFinite(lat)&&Double.isFinite(lon)&&Double.isFinite(accuracy)&&lat>=-90&&lat<=90&&lon>=-180&&lon<=180&&accuracy>0&&accuracy<=20000;}
    Result locate(double lat,double lon,double accuracy)throws JSONException{
        if(!valid(lat,lon,accuracy))return new Result("","");
        return new Result(match(cities,lat,lon,accuracy),match(regions,lat,lon,accuracy));
    }
    private static String match(JSONArray polygons,double lat,double lon,double accuracy)throws JSONException{
        String matched="";
        for(int i=0;i<polygons.length();i++){
            JSONObject p=polygons.getJSONObject(i);JSONArray b=p.getJSONArray("box");
            if(lat<b.getDouble(0)||lon<b.getDouble(1)||lat>b.getDouble(2)||lon>b.getDouble(3))continue;
            JSONArray outer=p.getJSONArray("outer"),inner=p.getJSONArray("inner");
            boolean enclosed=false,hole=false;double min=Double.POSITIVE_INFINITY;
            for(int j=0;j<outer.length();j++){JSONArray r=outer.getJSONArray(j);enclosed|=inside(r,lat,lon);min=Math.min(min,distance(r,lat,lon));}
            for(int j=0;j<inner.length();j++){JSONArray r=inner.getJSONArray(j);hole|=inside(r,lat,lon);min=Math.min(min,distance(r,lat,lon));}
            if(enclosed&&!hole&&min>Math.max(100,accuracy)*1.2){
                if(!matched.isEmpty())return "";matched=p.getString("name");
            }
        }
        return matched;
    }
    private static boolean inside(JSONArray ring,double lat,double lon)throws JSONException{
        boolean b=false;
        for(int i=1;i<ring.length();i++){
            JSONArray a=ring.getJSONArray(i-1),c=ring.getJSONArray(i);double y=a.getDouble(0),x=a.getDouble(1),v=c.getDouble(0),u=c.getDouble(1);
            if((y>lat)!=(v>lat)&&lon<(u-x)*(lat-y)/(v-y)+x)b=!b;
        }
        return b;
    }
    private static double distance(JSONArray r,double lat,double lon)throws JSONException{
        double sx=111320*Math.cos(Math.toRadians(lat)),sy=110574,min=Double.POSITIVE_INFINITY;
        for(int i=1;i<r.length();i++){
            JSONArray a=r.getJSONArray(i-1),b=r.getJSONArray(i);double x=(a.getDouble(1)-lon)*sx,y=(a.getDouble(0)-lat)*sy,u=(b.getDouble(1)-lon)*sx,v=(b.getDouble(0)-lat)*sy;
            double dx=u-x,dy=v-y,d=dx*dx+dy*dy,t=d==0?0:Math.max(0,Math.min(1,-(x*dx+y*dy)/d));
            min=Math.min(min,Math.hypot(x+t*dx,y+t*dy));
        }
        return min;
    }
}
