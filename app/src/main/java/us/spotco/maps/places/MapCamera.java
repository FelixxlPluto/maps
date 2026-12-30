/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 */
package us.spotco.maps.places;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A map position (middle and zoom), used to stay in place when switching maps. */
public final class MapCamera {
    public final double lat;
    public final double lon;
    public final double zoom;

    private static final Pattern CAMERA = Pattern.compile(
            "/@(-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?)(?:,(\\d+(?:\\.\\d+)?)([zm]))?");

    public MapCamera(double lat, double lon, double zoom) {
        this.lat = lat;
        this.lon = lon;
        this.zoom = Math.max(2, Math.min(20, zoom));
    }

    /**
     * Reads the position from a Google Maps address; null if there is none.
     * In satellite view the address holds the visible height in metres instead of a zoom level.
     */
    public static MapCamera fromGoogle(String url, double viewHeightDp) {
        if (url == null) return null;
        Matcher m = CAMERA.matcher(url);
        if (!m.find()) return null;
        double lat = Double.parseDouble(m.group(1));
        double lon = Double.parseDouble(m.group(2));
        if (!Place.validCoordinates(lat, lon)) return null;
        double zoom = 15;
        if ("z".equals(m.group(4))) {
            zoom = Double.parseDouble(m.group(3));
        } else if ("m".equals(m.group(4))) {
            double metresPerDp = Double.parseDouble(m.group(3)) / Math.max(1, viewHeightDp);
            double atZoomZero = 156543.03 * Math.cos(Math.toRadians(lat));
            zoom = Math.log(atZoomZero / metresPerDp) / Math.log(2);
        }
        return new MapCamera(lat, lon, zoom);
    }

    public String googleUrl() {
        return "https://www.google.com/maps/@" + Place.decimal(round(lat)) + "," + Place.decimal(round(lon))
                + "," + Place.decimal(Math.round(zoom * 100) / 100.0) + "z";
    }

    private static double round(double value) {
        return Math.round(value * 1e7) / 1e7;
    }

    /** Practically the same view: moved by less than 20 dp and about the same zoom. */
    public boolean isCloseTo(MapCamera other) {
        double degreesPerDp = 360 / (256 * Math.pow(2, zoom));
        return Math.abs(zoom - other.zoom) < 0.5
                && Math.abs(lon - other.lon) < 20 * degreesPerDp
                && Math.abs(lat - other.lat) < 20 * degreesPerDp * Math.cos(Math.toRadians(lat));
    }
}
