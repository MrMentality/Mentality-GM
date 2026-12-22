package com.mentality.glowingmobs;

/** UI range and render evidence are deliberately separate from model selection. */
final class HudChannels {
    static final int MARKER=1, NAME=2, HEALTH=4;
    private HudChannels(){}
    static int at(boolean marker,double px,double py,double pz,double ex,double ey,double ez) {
        int f=marker && Settings.highlightIncludes(px,py,pz,ex,ey,ez) ? MARKER : 0;
        if(Settings.labelIncludes(px,py,pz,ex,ey,ez))f|=NAME;
        if(Settings.healthIncludes(px,py,pz,ex,ey,ez))f|=HEALTH;
        return f;
    }
    /** A renderer may cull a perfectly valid tracked mob. A live matching identity,
     * not the presence of highlight vertices, is the source of truth for HUD anchors. */
    static int live(int channels,java.util.UUID expected,java.util.UUID tracked,boolean currentlyAlive){
        return currentlyAlive && expected.equals(tracked)?channels:0;
    }
    record Volume(int horizontal,boolean allHeights) {
        Volume add(Settings.DistanceMode mode,int blocks,int chunks){
            // A player can stand at either edge of a chunk. This is the broad phase;
            // floor-based exact tests above decide the actual boundary.
            boolean tall=mode==Settings.DistanceMode.CHUNKS;
            return new Volume(Math.max(horizontal,tall?16*(chunks+1):blocks),allHeights||tall);
        }
    }
    /** Finite horizontal union of only active channels; one query against the client's
     * spatial index. Never discover entities by requesting chunks or enumerating server worlds. */
    static Volume volume(boolean marker) {
        var v=new Volume(0,false);
        boolean needName=Settings.showNames() || (Settings.showHealthHearts() && Settings.healthRangeLinked());
        if(marker || (needName && Settings.labelRangeLinked()))
            v=v.add(Settings.distanceMode(),Settings.distance(),Settings.chunkRadius());
        if(needName && !Settings.labelRangeLinked())
            v=v.add(Settings.labelDistanceMode(),Settings.labelDistance(),Settings.labelChunkRadius());
        if(Settings.showHealthHearts() && !Settings.healthRangeLinked())
            v=v.add(Settings.healthDistanceMode(),Settings.healthDistance(),Settings.healthChunkRadius());
        return v;
    }
}
