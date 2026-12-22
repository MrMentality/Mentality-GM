package com.mentality.glowingmobs;

import java.util.function.BiFunction;
import java.util.function.ToIntFunction;

/** Fit names and optional annotations independently: the indicator never disappears because
 * a long name used the entire old 140-pixel name budget. */
final class HighlightLabel {
    private HighlightLabel(){}
    static String fit(String name,String suffix,int width,ToIntFunction<String> measure,BiFunction<String,Integer,String> trim){
        int available=Math.max(0,width-8);
        if(suffix.isEmpty())return trim.apply(name,Math.min(140,available));
        String tail=" "+suffix;
        int budget=Math.min(140,available-measure.applyAsInt(tail));
        if(budget<=0)return trim.apply(suffix,available);
        String head=trim.apply(name,budget);
        if(head.length()<name.length()){
            String ellipsis="…";int room=budget-measure.applyAsInt(ellipsis);
            if(room>0)head=trim.apply(name,room)+ellipsis;
        }
        return head.isEmpty()?suffix:head+tail;
    }
}
