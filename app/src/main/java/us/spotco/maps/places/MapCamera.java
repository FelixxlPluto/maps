/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 */
package us.spotco.maps.places;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What the flat map shows, read from the address: middle and zoom. */
public final class MapCamera {
    public final double lat;
    public final double lon;
    public final double zoom;

    // tilted, rotated, satellite-by-height and Street View addresses do not match: better no icon than a wrong one
    private static final Pattern CAMERA = Pattern.compile(
            "/@(-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?),(\\d+(?:\\.\\d+)?)z(?=$|[/?#])");

    private MapCamera(double lat, double lon, double zoom) {
        this.lat = lat;
        this.lon = lon;
        this.zoom = zoom;
    }

    public static MapCamera parse(String url) {
        if (url == null) return null;
        Matcher m = CAMERA.matcher(url);
        if (!m.find()) return null;
        return new MapCamera(Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2)), Double.parseDouble(m.group(3)));
    }

    /** Position of a point relative to the middle of the map, in CSS pixels (= dp): x right, y down. */
    public double[] offset(double pointLat, double pointLon) {
        double world = 256 * Math.pow(2, zoom);
        double x = (pointLon - lon) / 360;
        x -= Math.round(x); // the short way round the globe
        return new double[]{x * world, (mercator(pointLat) - mercator(lat)) * world};
    }

    private static double mercator(double latitude) {
        double s = Math.sin(Math.toRadians(Math.max(-85.05, Math.min(85.05, latitude))));
        return 0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI);
    }
}
