package com.mentality.glowingmobs;

/** Range from the player's world position, independent of the camera or render distance. */
final class SelectionRange {
    private SelectionRange() {}

    static boolean includes(Settings.DistanceMode mode, int blockRadius, int chunkRadius,
                            double px, double py, double pz, double ex, double ey, double ez) {
        if (!Double.isFinite(px) || !Double.isFinite(py) || !Double.isFinite(pz)
                || !Double.isFinite(ex) || !Double.isFinite(ey) || !Double.isFinite(ez)) return false;
        if (mode == Settings.DistanceMode.CHUNKS) {
            // Floor, not cast/truncation: -0.001 is in chunk -1, -16.001 is in chunk -2.
            return Math.abs(chunk(px) - chunk(ex)) <= chunkRadius
                    && Math.abs(chunk(pz) - chunk(ez)) <= chunkRadius;
        }
        double dx = px - ex, dy = py - ey, dz = pz - ez;
        return dx * dx + dy * dy + dz * dz <= (double) blockRadius * blockRadius;
    }

    private static double chunk(double pos) { return Math.floor(Math.floor(pos) / 16.0); }
}
