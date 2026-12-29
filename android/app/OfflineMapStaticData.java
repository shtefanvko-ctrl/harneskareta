package org.microcore.genesis.lab;

import java.io.*;
import java.lang.ref.SoftReference;
import java.util.*;

/** One release-pinned public city snapshot. No Activity, GPS fix, route, user, or filter is retained. */
final class OfflineMapStaticData {
    interface Assets { InputStream open(String path) throws IOException; }
    private static SoftReference<OfflineMapStaticData> cached = new SoftReference<>(null);
    final OfflineRoadGraph graph;
    final List<OfflinePlaces.Place> places;
    final List<OfflineRoadNames.Name> names;
    final OfflineRoadRenderIndex index;
    private OfflineMapStaticData(OfflineRoadGraph graph,List<OfflinePlaces.Place> places,List<OfflineRoadNames.Name> names,OfflineRoadRenderIndex index){
        this.graph=graph;this.places=places;this.names=names;this.index=index;
    }
    /** Called on the existing worker only. The monitor serializes concurrent cold first opens. */
    static synchronized OfflineMapStaticData get(Assets assets)throws Exception{
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("map load interrupted");
        OfflineMapStaticData hit=cached.get();
        if(hit!=null)return hit;
        OfflineRoadGraph graph; List<OfflinePlaces.Place> places;
        try(InputStream in=assets.open("offline-map/oskemen-road-v1.bin.gz")){graph=OfflineRoadGraph.read(in);}
        try(InputStream in=assets.open("offline-map/oskemen-poi-v1.json")){places=OfflinePlaces.read(in);}
        List<OfflineRoadNames.Name> names;
        try(InputStream in=assets.open("offline-map/oskemen-road-names-v1.json")){names=OfflineRoadNames.read(in,graph);}
        catch(Exception invalidNames){names=Collections.emptyList();}
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("map load interrupted");
        OfflineRoadRenderIndex index=OfflineRoadRenderIndex.build(graph);
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("map load interrupted");
        OfflineMapStaticData loaded=new OfflineMapStaticData(graph,places,names,index);
        // Keep fallback map working, but allow the next open to retry unavailable labels.
        if(!names.isEmpty())cached=new SoftReference<>(loaded);
        return loaded;
    }
    static synchronized void clear(){cached.clear();}
}
