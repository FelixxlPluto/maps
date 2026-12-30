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
    /** Own emoji, or null. */
    public final String icon;
    /** Name of the list this place is in, or null. */
    public final String list;

    public Place(String name, double lat, double lon, String link, String time) {
        this(name, lat, lon, link, time, null, null);
    }

    public Place(String name, double lat, double lon, String link, String time, String icon, String list) {
        this.list = list == null || list.trim().isEmpty() ? null : list.trim();
        this.icon = this.list == null ? firstEmoji(icon) : null; // either a list or an own icon
        this.lat = lat;
        this.lon = lon;
        this.name = name == null || name.trim().isEmpty() ? coordinates(lat, lon) : name.trim();
        this.link = isMapsLink(link) ? link : null;
        this.time = time;
    }

    public Place edited(String newName, String newIcon, String newList) {
        return new Place(newName, lat, lon, link, time, newIcon, newList);
    }

    /** The first emoji of the text, including skin tone, flags and joined emojis; null if there is none. */
    public static String firstEmoji(String text) {
        if (text == null || text.trim().isEmpty()) return null;
        String s = text.trim();
        int first = s.codePointAt(0);
        int end = Character.charCount(first);
        boolean keycap = first < 0x80 && s.indexOf(0x20E3) > 0 && "0123456789#*".indexOf(first) >= 0;
        boolean symbol = first == 0xA9 || first == 0xAE || first == 0x203C || first == 0x2049
                || (first >= 0x2190 && !Character.isLetterOrDigit(first));
        // e.g. the info sign: a letter that is turned into an emoji by the following FE0F
        boolean presented = first > 0x7F && end < s.length() && s.charAt(end) == 0xFE0F;
        if (!keycap && !symbol && !presented) return null;
        boolean flag = first >= 0x1F1E6 && first <= 0x1F1FF;
        while (end < s.length()) {
            int c = s.codePointAt(end);
            if (c == 0xFE0F || c == 0xFE0E || c == 0x20E3 || (c >= 0x1F3FB && c <= 0x1F3FF) || (c >= 0xE0020 && c <= 0xE007F)) {
                end += Character.charCount(c);
            } else if (c == 0x200D && end + 1 < s.length()) {
                end += 1 + Character.charCount(s.codePointAt(end + 1));
            } else if (flag && c >= 0x1F1E6 && c <= 0x1F1FF) {
                end += Character.charCount(c);
                flag = false;
            } else {
                break;
            }
        }
        return s.substring(0, end);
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
