package com.mentality.glowingmobs;

import java.util.LinkedHashMap;
import java.util.concurrent.*;
import java.util.function.IntSupplier;

/** One asynchronous computation per key. A late task cannot replace a reloaded or evicted entry. */
final class PaletteCache<K> {
    private static final class Entry{int color=-1;}
    private final LinkedHashMap<K,Entry> entries=new LinkedHashMap<>(32,.75f,true);
    private final Executor worker;
    private final int cap;
    PaletteCache(int capacity,Executor executor){cap=capacity;worker=executor;}
    synchronized int get(K id,IntSupplier lookup){
        Entry found=entries.get(id);if(found!=null)return found.color;
        Entry entry=new Entry();entries.put(id,entry);
        try{
            worker.execute(()->{
                int color;
                try{color=lookup.getAsInt();}catch(RuntimeException ignored){color=-1;}
                synchronized(this){if(entries.get(id)==entry)entry.color=color;}
            });
            if(entries.size()>cap)entries.remove(entries.keySet().iterator().next());
        }catch(RejectedExecutionException full){entries.remove(id);}
        return entry.color;
    }
    synchronized void clear(){entries.clear();}
}
