package org.microcore.genesis.lab;

/** Local metric projection and bounded viewport for the Oskemen graph.
 * Rendering and hit testing share exactly this transform. No location inference. */
final class OfflineViewport {
    static final double LAT_M=111195.08;
    static final double LON_M=LAT_M*Math.cos(Math.toRadians((OfflineRoadGraph.NORTH+OfflineRoadGraph.SOUTH)/2));
    static final double WORLD_W=(OfflineRoadGraph.EAST-OfflineRoadGraph.WEST)*LON_M;
    static final double WORLD_H=(OfflineRoadGraph.NORTH-OfflineRoadGraph.SOUTH)*LAT_M;
    static final double MIN_ZOOM=1,MAX_ZOOM=128;
    static final class Point {
        final double x,y;
        Point(double x,double y){this.x=x;this.y=y;}
    }
    private double width,height,zoom=1,centerX=WORLD_W/2,centerY=WORLD_H/2,scale;
    OfflineViewport(double w,double h){resize(w,h);}
    private static boolean finite(double... values){for(double v:values)if(!Double.isFinite(v))return false;return true;}
    private static double clamp(double x,double lo,double hi){return Math.max(lo,Math.min(hi,x));}
    private void bound(){
        scale=Math.min(width/WORLD_W,height/WORLD_H)*zoom;
        double hx=width/(2*scale),hy=height/(2*scale);
        centerX=hx>=WORLD_W/2?WORLD_W/2:clamp(centerX,hx,WORLD_W-hx);
        centerY=hy>=WORLD_H/2?WORLD_H/2:clamp(centerY,hy,WORLD_H-hy);
    }
    void resize(double w,double h){
        if(!finite(w,h)||w<1||h<1||w>32768||h>32768)throw new IllegalArgumentException("map viewport size");
        width=w;height=h;bound();
    }
    double zoom(){return zoom;}
    double scale(){return scale;}
    Point screen(double lat,double lon){
        return worldToScreen((lon-OfflineRoadGraph.WEST)*LON_M,(OfflineRoadGraph.NORTH-lat)*LAT_M);
    }
    Point worldToScreen(double x,double y){
        return new Point(screenX(x),screenY(y));
    }
    double screenX(double worldX){return (worldX-centerX)*scale+width/2;}
    double screenY(double worldY){return (worldY-centerY)*scale+height/2;}
    Point screenToWorld(double x,double y){
        return new Point(centerX+(x-width/2)/scale,centerY+(y-height/2)/scale);
    }
    /** Returns latitude, longitude in x,y, or null for blank margin/outside map. */
    Point coordinates(double x,double y){
        if(!finite(x,y)||x<0||x>width||y<0||y>height)return null;
        Point p=screenToWorld(x,y);
        if(p.x<-.000001||p.y<-.000001||p.x>WORLD_W+.000001||p.y>WORLD_H+.000001)return null;
        return new Point(OfflineRoadGraph.NORTH-clamp(p.y,0,WORLD_H)/LAT_M,
                OfflineRoadGraph.WEST+clamp(p.x,0,WORLD_W)/LON_M);
    }
    void pan(double dx,double dy){
        if(!finite(dx,dy))return;
        centerX-=clamp(dx,-width*128,width*128)/scale;
        centerY-=clamp(dy,-height*128,height*128)/scale;bound();
    }
    void zoomAt(double factor,double x,double y){
        if(!finite(factor,x,y)||factor<=0)return;
        x=clamp(x,0,width);y=clamp(y,0,height);
        Point anchor=screenToWorld(x,y);
        zoom=clamp(zoom*clamp(factor,1.0/128,128),MIN_ZOOM,MAX_ZOOM);
        scale=Math.min(width/WORLD_W,height/WORLD_H)*zoom;
        centerX=anchor.x-(x-width/2)/scale;centerY=anchor.y-(y-height/2)/scale;bound();
    }
    boolean focus(double lat,double lon,double newZoom){
        if(!OfflineRoadGraph.inBounds(lat,lon)||!finite(newZoom)||newZoom<MIN_ZOOM||newZoom>MAX_ZOOM)return false;
        centerX=(lon-OfflineRoadGraph.WEST)*LON_M;centerY=(OfflineRoadGraph.NORTH-lat)*LAT_M;zoom=newZoom;bound();return true;
    }
    boolean fit(double lat1,double lon1,double lat2,double lon2,double padding){
        if(!OfflineRoadGraph.inBounds(lat1,lon1)||!OfflineRoadGraph.inBounds(lat2,lon2)||!finite(padding)||padding<0||padding*2>=Math.min(width,height))return false;
        double x1=(lon1-OfflineRoadGraph.WEST)*LON_M,x2=(lon2-OfflineRoadGraph.WEST)*LON_M;
        double y1=(OfflineRoadGraph.NORTH-lat1)*LAT_M,y2=(OfflineRoadGraph.NORTH-lat2)*LAT_M;
        double spanX=Math.abs(x1-x2),spanY=Math.abs(y1-y2);
        double base=Math.min(width/WORLD_W,height/WORLD_H);
        double desired=Math.min(spanX==0?Double.POSITIVE_INFINITY:(width-2*padding)/spanX,spanY==0?Double.POSITIVE_INFINITY:(height-2*padding)/spanY);
        centerX=(x1+x2)/2;centerY=(y1+y2)/2;zoom=clamp(desired/base,1,MAX_ZOOM);bound();return true;
    }
    /** Fit the real route bounding rectangle into the unobscured part of the full map.
     * A framing move may expose blank background underneath overlays. Manual pan/zoom
     * retains the existing world bounds. If geometry cannot fit at allowed zoom, refuse. */
    boolean fitVisible(double south,double west,double north,double east,double left,double top,double right,double bottom,double padding){
        if(!OfflineRoadGraph.inBounds(south,west)||!OfflineRoadGraph.inBounds(north,east)||south>north||west>east
                ||!finite(left,top,right,bottom,padding)||left<0||top<0||right>width||bottom>height
                ||right<=left||bottom<=top||padding<0||padding*2>=Math.min(right-left,bottom-top))return false;
        double x1=(west-OfflineRoadGraph.WEST)*LON_M,x2=(east-OfflineRoadGraph.WEST)*LON_M;
        double y1=(OfflineRoadGraph.NORTH-north)*LAT_M,y2=(OfflineRoadGraph.NORTH-south)*LAT_M;
        double base=Math.min(width/WORLD_W,height/WORLD_H);
        double desired=Math.min(x2==x1?Double.POSITIVE_INFINITY:(right-left-2*padding)/(x2-x1),
            y2==y1?Double.POSITIVE_INFINITY:(bottom-top-2*padding)/(y2-y1));
        if(desired<base-1e-12)return false;
        double z=clamp(desired/base,MIN_ZOOM,MAX_ZOOM),s=base*z;
        centerX=(x1+x2)/2-(left/2+right/2-width/2)/s;
        centerY=(y1+y2)/2-(top/2+bottom/2-height/2)/s;
        zoom=z;scale=s;
        return true;
    }
    /** Shared hit-test. Hidden points never win, and off-screen points cannot be selected.
     * Return array index or -1. Equal distances retain the stable first index. */
    int hit(double x,double y,double radius,double[] lat,double[] lon,boolean[] visible){
        if(!finite(x,y,radius)||x<0||x>width||y<0||y>height||radius<=0||radius>256
                ||lat==null||lon==null||visible==null||lat.length!=lon.length||lat.length!=visible.length)return -1;
        int winner=-1;double best=radius*radius;
        for(int i=0;i<lat.length;i++){
            if(!visible[i]||!OfflineRoadGraph.inBounds(lat[i],lon[i]))continue;
            Point p=screen(lat[i],lon[i]);
            if(p.x<0||p.x>width||p.y<0||p.y>height)continue;
            double d=(x-p.x)*(x-p.x)+(y-p.y)*(y-p.y);
            if(d<best||(winner<0&&d==best)){best=d;winner=i;}
        }
        return winner;
    }
}
