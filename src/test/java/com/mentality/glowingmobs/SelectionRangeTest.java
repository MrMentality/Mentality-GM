package com.mentality.glowingmobs;

import org.junit.jupiter.api.Test;
import static com.mentality.glowingmobs.Settings.DistanceMode.*;
import static org.junit.jupiter.api.Assertions.*;

class SelectionRangeTest {
    @Test void blockRangeIsAnInclusiveSphereWithAltitude() {
        assertTrue(SelectionRange.includes(BLOCKS, 64, 0, -3, 10, -5, -3, 74, -5));
        assertFalse(SelectionRange.includes(BLOCKS, 64, 16, -3, 10, -5, -3, 74.0001, -5));
        assertTrue(SelectionRange.includes(BLOCKS, 50, 0, 0, 0, 0, -30, 0, 40));
        assertFalse(SelectionRange.includes(BLOCKS, 50, 16, 0, 0, 0, -30, 1, 40));
    }

    @Test void zeroRadiusIsThePlayersOwnChunkNotDistanceFromChunkCenter() {
        assertTrue(SelectionRange.includes(CHUNKS, 8, 0, 0.0001, -60, 15.999, 15.999, 2000, 0));
        assertFalse(SelectionRange.includes(CHUNKS, 256, 0, 15.999, 64, 0, 16, 64, 0));
        assertFalse(SelectionRange.includes(CHUNKS, 256, 0, 0, 64, -0.001, -0.001, 64, -0.001));
        assertFalse(SelectionRange.includes(CHUNKS, 256, 0, 0, 64, 0, -Double.MIN_VALUE, 64, 0));
    }

    @Test void chunksUseFloorAndChebyshevAcrossNegativeCoordinates() {
        assertTrue(SelectionRange.includes(CHUNKS, 8, 0, -0.001, 0, -15.9, -16, 2000, -0.001));
        assertFalse(SelectionRange.includes(CHUNKS, 256, 0, -0.001, 0, -15.9, -16.001, 0, -0.001));
        assertTrue(SelectionRange.includes(CHUNKS, 8, 1, -16, 0, -16, -16.001, 2000, 15.9));
        assertFalse(SelectionRange.includes(CHUNKS, 256, 1, -16, 0, -16, -16.001, 0, 16));
        assertTrue(SelectionRange.includes(CHUNKS, 64, 2, 0, 0, 0, 47.999, 0, -32));
        assertFalse(SelectionRange.includes(CHUNKS, 64, 2, 0, 0, 0, 48, 0, -32));
    }

    @Test void malformedCoordinatesDoNotCreateSelections() {
        for (var mode : Settings.DistanceMode.values()) {
            assertFalse(SelectionRange.includes(mode, 256, 16, 0, 0, 0, Double.NaN, 0, 0));
            assertFalse(SelectionRange.includes(mode, 256, 16, 0, 0, 0, 0, Double.POSITIVE_INFINITY, 0));
            assertFalse(SelectionRange.includes(mode, 256, 16, 0, 0, 0, 0, 0, Double.NEGATIVE_INFINITY));
        }
    }
}
