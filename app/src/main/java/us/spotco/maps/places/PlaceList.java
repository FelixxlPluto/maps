/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 */
package us.spotco.maps.places;

/** A list of places with an optional emoji. */
public final class PlaceList {
    public final String name;
    public final String icon;

    public PlaceList(String name, String icon) {
        this.name = name.trim();
        this.icon = Place.firstEmoji(icon);
    }
}
