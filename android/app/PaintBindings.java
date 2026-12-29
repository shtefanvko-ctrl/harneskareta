package org.microcore.genesis.lab;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.function.Consumer;
/** Main-thread paint slots; latest writer owns a slot. No model or preference access. */
final class PaintBindings<T> {
    private final LinkedHashMap<String,Consumer<T>> slots=new LinkedHashMap<>();
    private boolean refreshing;
    void bind(String key,Consumer<T> painter,T target){
        Objects.requireNonNull(key);Objects.requireNonNull(painter);Objects.requireNonNull(target);
        slots.put(key,painter);painter.accept(target);
    }
    void clear(String key){slots.remove(key);}
    int size(){return slots.size();}
    void refresh(T target){
        Objects.requireNonNull(target);
        if(refreshing)return;
        refreshing=true;
        try{
            // A reentrant clear/replacement may invalidate a stale callback.
            for(java.util.Map.Entry<String,Consumer<T>> e:new LinkedHashMap<>(slots).entrySet())
                if(slots.get(e.getKey())==e.getValue())e.getValue().accept(target);
        }finally{refreshing=false;}
    }
}
