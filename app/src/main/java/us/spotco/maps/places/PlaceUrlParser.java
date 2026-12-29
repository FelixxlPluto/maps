/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 */
package us.spotco.maps.places;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads name and coordinates from a Google Maps address. */
public final class PlaceUrlParser {

    public static final class Result {
        public final String name;
        public final double lat;
        public final double lon;
        /** true: only the centre of the map was found, not a place. */
        public final boolean mapCenterOnly;
        public final String link;

        Result(String name, double lat, double lon, boolean mapCenterOnly, String link) {
            this.name = name;
            this.lat = lat;
            this.lon = lon;
            this.mapCenterOnly = mapCenterOnly;
            this.link = link;
        }
    }

    private static final String NUMBER = "(-?\\d+(?:\\.\\d+)?)";
    private static final Pattern PLACE = Pattern.compile("!3d" + NUMBER + "!4d" + NUMBER);
    private static final Pattern CENTER = Pattern.compile("/@" + NUMBER + "," + NUMBER);
    private static final Pattern NAME = Pattern.compile("/maps/place/([^/?#]+)");

    private PlaceUrlParser() {
    }

    /** @return null if the address contains no usable coordinates. */
    public static Result parse(String url) {
        if (!Place.isMapsLink(url)) return null;
        String text = url.replace("%21", "!").replace("%40", "@").replace("%2C", ",");

        // the last !3d!4d pair belongs to the selected place
        double[] place = null;
        Matcher m = PLACE.matcher(text);
        while (m.find()) {
            double[] found = pair(m);
            if (found != null) place = found;
        }
        boolean centerOnly = place == null;
        if (centerOnly) {
            m = CENTER.matcher(text);
            if (m.find()) place = pair(m);
        }
        if (place == null) return null;

        // tracking parameters after "?" are not needed to reopen the place
        String link = centerOnly ? null : url.split("[?#]", 2)[0];
        return new Result(name(url), place[0], place[1], centerOnly, link);
    }

    private static double[] pair(Matcher m) {
        double lat = Double.parseDouble(m.group(1));
        double lon = Double.parseDouble(m.group(2));
        return Place.validCoordinates(lat, lon) ? new double[]{lat, lon} : null;
    }

    private static String name(String url) {
        Matcher m = NAME.matcher(url);
        if (!m.find()) return "";
        String raw = m.group(1);
        if (raw.startsWith("@") || raw.startsWith("data=")) return "";
        try {
            return URLDecoder.decode(raw, "UTF-8").trim();
        } catch (IllegalArgumentException | UnsupportedEncodingException e) {
            return raw;
        }
    }
}
