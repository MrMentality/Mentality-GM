package com.mentality.glowingmobs;

import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Maps camera-relative positions to normalized HUD coordinates, rejecting offscreen and back-facing points. */
final class MarkerProjection {
    private MarkerProjection() {}
    static boolean project(Matrix4f projectionView, double x, double y, double z, Vector4f clip) {
        projectionView.transform(clip.set((float) x, (float) y, (float) z, 1.0F));
        float w = clip.w;
        if (!Float.isFinite(w) || w < 1.0E-4F || !Float.isFinite(clip.x) || !Float.isFinite(clip.y) || !Float.isFinite(clip.z)
                || clip.x < -w || clip.x > w || clip.y < -w || clip.y > w || clip.z < -w || clip.z > w) return false;
        clip.set(0.5F + 0.5F * clip.x / w, 0.5F - 0.5F * clip.y / w, clip.z / w, 1.0F);
        return true;
    }
}
