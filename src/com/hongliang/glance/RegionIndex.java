package com.hongliang.glance;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Local city/district reverse geocoding from the bundled boundary index (WGS84). */
final class RegionIndex {
    private static final int MAGIC = 0x44474731; // DGG1
    private static final double SCALE = 100000.0;
    private final Region[] regions;

    private RegionIndex(Region[] regions) { this.regions = regions; }

    static RegionIndex read(InputStream data) throws IOException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(data));
        if (in.readInt() != MAGIC) throw new IOException("Unexpected region index format");
        int count = in.readUnsignedShort();
        Region[] regions = new Region[count];
        for (int i = 0; i < count; i++) regions[i] = new Region(in);
        if (in.read() != -1) throw new IOException("Unexpected region index trailing data");
        return new RegionIndex(regions);
    }

    String[] find(double lat, double lon) {
        if (!Double.isFinite(lat) || !Double.isFinite(lon)) return null;
        double x = lon * SCALE, y = lat * SCALE;
        for (Region r : regions) {
            if (x < r.minX || x > r.maxX || y < r.minY || y > r.maxY) continue;
            for (int[][] polygon : r.polygons) {
                if (!contains(polygon[0], x, y)) continue;
                boolean hole = false;
                for (int h = 1; h < polygon.length; h++) {
                    if (contains(polygon[h], x, y)) { hole = true; break; }
                }
                if (!hole) return new String[]{r.code, r.name};
            }
        }
        return null;
    }

    private static boolean contains(int[] ring, double x, double y) {
        boolean inside = false;
        for (int i = 0, j = ring.length - 2; i < ring.length; j = i, i += 2) {
            int ay = ring[i + 1], by = ring[j + 1], ax = ring[i], bx = ring[j];
            if ((ay > y) != (by > y) && x < (bx - ax) * (y - ay) / (by - ay) + ax) inside = !inside;
        }
        return inside;
    }

    private static final class Region {
        final String code, name;
        final int minX, minY, maxX, maxY;
        final int[][][] polygons;
        Region(DataInputStream in) throws IOException {
            code = Integer.toString(in.readInt());
            name = in.readUTF();
            minX = in.readInt(); minY = in.readInt(); maxX = in.readInt(); maxY = in.readInt();
            polygons = new int[in.readUnsignedShort()][][];
            for (int p = 0; p < polygons.length; p++) {
                int[][] rings = new int[in.readUnsignedShort()][];
                if (rings.length == 0) throw new IOException("Empty polygon");
                for (int r = 0; r < rings.length; r++) {
                    int[] xy = new int[in.readUnsignedShort() * 2];
                    if (xy.length < 6) throw new IOException("Incomplete ring");
                    for (int i = 0; i < xy.length; i++) xy[i] = in.readInt();
                    rings[r] = xy;
                }
                polygons[p] = rings;
            }
        }
    }
}
