package com.mentality.glowingmobs;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import static com.mentality.glowingmobs.RenderCompatibility.ShaderState.*;
import static com.mentality.glowingmobs.Settings.DisplayMode.*;
import static org.junit.jupiter.api.Assertions.*;

class RenderCompatibilityTest {
    @Test void autoPreservesNativeInKnownPipelinesAndAllowsManualSelection() {
        assertFalse(RenderCompatibility.useMarker(AUTO, OFF));
        assertFalse(RenderCompatibility.useMarker(AUTO, ACTIVE));
        assertTrue(RenderCompatibility.useMarker(AUTO, UNKNOWN));
        assertFalse(RenderCompatibility.useMarker(NATIVE, ACTIVE));
        assertTrue(RenderCompatibility.useMarker(MARKER, OFF));
    }

    @Test void fixesOnlyKnownUniformUndersizing() {
        assertTrue(RenderCompatibility.needsOutlineViewport(0, 0, 1365, 768, 2048, 1152));
        assertTrue(RenderCompatibility.needsOutlineViewport(0, 0, 1536, 864, 2048, 1152));
        assertFalse(RenderCompatibility.needsOutlineViewport(0, 0, 2048, 1152, 2048, 1152));
        assertFalse(RenderCompatibility.needsOutlineViewport(0, 0, 2304, 1296, 2048, 1152));
        assertFalse(RenderCompatibility.needsOutlineViewport(0, 0, 1024, 768, 2048, 1152));
        assertFalse(RenderCompatibility.needsOutlineViewport(20, 0, 1365, 768, 2048, 1152));
        assertFalse(RenderCompatibility.needsOutlineViewport(0, 0, 0, 0, 2048, 1152));
    }

    @Test void markerCoordinatesAlignWithPerspectiveAndGuiOrigin() {
        var matrix = new Matrix4f().perspective((float) Math.toRadians(90), 2f, 0.05f, 100f);
        var v = new Vector4f();
        assertTrue(MarkerProjection.project(matrix, 0, 0, -5, v));
        assertEquals(0.5f, v.x, 0.00001f);
        assertEquals(0.5f, v.y, 0.00001f);
        assertTrue(MarkerProjection.project(matrix, 5, 2.5, -5, v));
        assertEquals(0.75f, v.x, 0.00001f);
        assertEquals(0.25f, v.y, 0.00001f);
        assertTrue(MarkerProjection.project(new Matrix4f(matrix).rotateY((float) Math.toRadians(90)), 5, 0, 0, v));
        assertEquals(0.5f, v.x, 0.00001f);
    }

    @Test void markerRejectsPointsBehindCameraOutsideViewportOrNonFinite() {
        var matrix = new Matrix4f().perspective((float) Math.toRadians(90), 2f, 0.05f, 100f);
        var v = new Vector4f();
        assertFalse(MarkerProjection.project(matrix, 0, 0, 5, v));
        assertFalse(MarkerProjection.project(matrix, 10, 0, -2, v));
        assertFalse(MarkerProjection.project(matrix, 0, 0, -0.02, v));
        assertFalse(MarkerProjection.project(matrix, 0, 0, -120, v));
        assertFalse(MarkerProjection.project(matrix, Double.NaN, 0, -5, v));
    }
}
