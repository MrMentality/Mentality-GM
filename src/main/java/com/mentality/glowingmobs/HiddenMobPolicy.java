package com.mentality.glowingmobs;

/** The switches expand visibility only for the corresponding kind. User selection, server
 * permission and range checks still run first; actual invisibility is not the same as invisibility
 * to this viewer (a teammate can be translucent rather than completely invisible). */
final class HiddenMobPolicy {
    private HiddenMobPolicy(){}
    static boolean allowHidden(boolean mob,boolean player,boolean allowMobs,boolean allowPlayers){
        return (mob && allowMobs) || (player && allowPlayers);
    }
    static boolean visibleToOverlay(boolean invisibleToViewer,boolean allowKind){
        return !invisibleToViewer || allowKind;
    }
    static int chooseColor(int base,boolean invisible,boolean allowKind,boolean override,int rgb){
        return base>=0 && invisible && allowKind && override ? rgb : base;
    }
    static boolean annotate(boolean invisible,boolean mobOrPlayer,boolean showSuffix){
        return invisible && mobOrPlayer && showSuffix;
    }
    static boolean needsPrivateBody(boolean matchingWorldSubmission,boolean hasVanillaLayer,boolean bodyVisible,boolean translucent){
        return matchingWorldSubmission && !hasVanillaLayer && !bodyVisible && !translucent;
    }
}
