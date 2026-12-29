/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 */
package us.spotco.maps.places;

import java.math.BigDecimal;

/** A saved place. Immutable. */
public final class Place {
    public final String name;
    public final double lat;
    public final double lon;
    /** Google Maps page of the place, or null. */
    public final String link;
    /** Time of saving (ISO 8601, UTC), or null. */
    public final String time;

    public Place(String name, double lat, double lon, String link, String time) {
        this.lat = lat;
        this.lon = lon;
        this.name = name == null || name.trim().isEmpty() ? coordinates(lat, lon) : name.trim();
        this.link = isMapsLink(link) ? link : null;
        this.time = time;
    }

    public Place withName(String newName) {
        return new Place(newName, lat, lon, link, time);
    }

    /** Same spot (about 10 cm), whatever the name. */
    public boolean sameLocation(Place other) {
        return Math.abs(lat - other.lat) < 1e-6 && Math.abs(lon - other.lon) < 1e-6;
    }

    public String openUrl() {
        return link != null ? link : "https://www.google.com/maps/place/" + decimal(lat) + "," + decimal(lon);
    }

    public static boolean validCoordinates(double lat, double lon) {
        return lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180;
    }

    /** Plain decimal notation, never 1.0E-5. */
    public static String decimal(double value) {
        return BigDecimal.valueOf(value).toPlainString();
    }

    public static String coordinates(double lat, double lon) {
        return decimal(lat) + ", " + decimal(lon);
    }

    /** Only https Google Maps addresses may be stored or opened. */
    public static boolean isMapsLink(String link) {
        return link != null && link.length() <= 4000
                && link.matches("https://(www\\.google\\.com|maps\\.google\\.com|google\\.com)/maps([/?][^\\s]*)?");
    }
}
