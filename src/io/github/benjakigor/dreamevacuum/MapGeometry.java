// SPDX-License-Identifier: Apache-2.0
package io.github.benjakigor.dreamevacuum;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Pure map maths: where each room of the Dreame map camera sits in the map picture, and the picture's size. */
public final class MapGeometry {
    private MapGeometry() {}

    /** Width and height of a PNG from its first 24 bytes, or null when the bytes are not a PNG. */
    public static int[] pngSize(byte[] head, int length) {
        if (length < 24) return null;
        int[] signature = {0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        for (int i = 0; i < 8; i++) if ((head[i] & 0xFF) != signature[i]) return null;
        int w = ((head[16] & 0xFF) << 24) | ((head[17] & 0xFF) << 16) | ((head[18] & 0xFF) << 8) | (head[19] & 0xFF);
        int h = ((head[20] & 0xFF) << 24) | ((head[21] & 0xFF) << 16) | ((head[22] & 0xFF) << 8) | (head[23] & 0xFF);
        return w > 0 && h > 0 && w <= 20000 && h <= 20000 ? new int[] {w, h} : null;
    }

    /** A text that changes whenever the picture's size or the room places can change. */
    public static String signature(Map<?, ?> attributes) {
        return attributes.get("map_id") + "|" + attributes.get("rotation") + "|" + attributes.get("calibration_points")
                + "|" + attributes.get("rooms");
    }

    private static double num(Object value) {
        return value instanceof Number ? ((Number) value).doubleValue() : Double.NaN;
    }

    private static double[] point(Object entry, String side) {
        Object part = entry instanceof Map ? ((Map<?, ?>) entry).get(side) : null;
        if (!(part instanceof Map)) return null;
        double x = num(((Map<?, ?>) part).get("x")), y = num(((Map<?, ?>) part).get("y"));
        return Double.isNaN(x) || Double.isNaN(y) ? null : new double[] {x, y};
    }

    /**
     * The card data for the map: {w, h, fs, zones: [{id, name, x, y, w, h, cx, cy}]} in picture pixels, or null when
     * the camera attributes do not hold what the maths needs. The picture's pixels follow the calibration points, a
     * vacuum position (0, 0), (1000, 0) and (0, 1000) with their places in the picture, so a rotated map works too.
     */
    public static Map<String, Object> zones(Map<?, ?> attributes, int width, int height) {
        Object calibration = attributes.get("calibration_points");
        Object rooms = attributes.get("rooms");
        if (!(calibration instanceof List) || ((List<?>) calibration).size() < 3 || !(rooms instanceof Map)) return null;
        double[] vo = null, vx = null, vy = null, mo = null, mx = null, my = null;
        for (Object entry : (List<?>) calibration) {
            double[] v = point(entry, "vacuum"), m = point(entry, "map");
            if (v == null || m == null) continue;
            if (v[0] == 0 && v[1] == 0) { vo = v; mo = m; }
            else if (v[0] == 1000 && v[1] == 0) { vx = v; mx = m; }
            else if (v[0] == 0 && v[1] == 1000) { vy = v; my = m; }
        }
        if (mo == null || mx == null || my == null) return null;
        // Picture pixels per vacuum unit along each vacuum axis.
        final double ax = (mx[0] - mo[0]) / 1000, ay = (mx[1] - mo[1]) / 1000;
        final double bx = (my[0] - mo[0]) / 1000, by = (my[1] - mo[1]) / 1000;
        final double ox = mo[0], oy = mo[1];
        List<Map<String, Object>> zones = new ArrayList<>();
        for (Object value : ((Map<?, ?>) rooms).values()) {
            if (!(value instanceof Map)) continue;
            Map<?, ?> room = (Map<?, ?>) value;
            double x0 = num(room.get("x0")), y0 = num(room.get("y0")), x1 = num(room.get("x1")), y1 = num(room.get("y1"));
            double id = num(room.get("room_id"));
            if (Double.isNaN(x0) || Double.isNaN(y0) || Double.isNaN(x1) || Double.isNaN(y1) || Double.isNaN(id)) continue;
            double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
            for (double[] corner : new double[][] {{x0, y0}, {x1, y0}, {x0, y1}, {x1, y1}}) {
                double px = ox + ax * corner[0] + bx * corner[1];
                double py = oy + ay * corner[0] + by * corner[1];
                minX = Math.min(minX, px); maxX = Math.max(maxX, px);
                minY = Math.min(minY, py); maxY = Math.max(maxY, py);
            }
            minX = Math.max(0, minX); minY = Math.max(0, minY);
            maxX = Math.min(width, maxX); maxY = Math.min(height, maxY);
            if (maxX - minX < 4 || maxY - minY < 4) continue;
            Map<String, Object> zone = new HashMap<>();
            zone.put("id", (int) id);
            Object name = room.get("name");
            zone.put("name", name instanceof String ? name : "Room " + (int) id);
            zone.put("x", round(minX)); zone.put("y", round(minY));
            zone.put("w", round(maxX - minX)); zone.put("h", round(maxY - minY));
            zone.put("cx", round((minX + maxX) / 2)); zone.put("cy", round((minY + maxY) / 2));
            zones.add(zone);
        }
        if (zones.isEmpty() || zones.size() > 60) return null;
        // Biggest first, so a small room that sits inside a bigger room's box is drawn, and touched, on top.
        Collections.sort(zones, new Comparator<Map<String, Object>>() {
            @Override public int compare(Map<String, Object> a, Map<String, Object> b) {
                return Double.compare(area(b), area(a));
            }
        });
        Map<String, Object> out = new HashMap<>();
        out.put("w", width);
        out.put("h", height);
        out.put("fs", Math.max(10, Math.min(width, height) / 25));
        out.put("zones", new ArrayList<Object>(zones));
        return out;
    }

    private static double area(Map<String, Object> zone) {
        return ((Number) zone.get("w")).doubleValue() * ((Number) zone.get("h")).doubleValue();
    }

    private static double round(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
