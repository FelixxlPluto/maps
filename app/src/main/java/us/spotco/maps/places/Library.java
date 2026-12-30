/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 */
package us.spotco.maps.places;

import java.util.ArrayList;
import java.util.List;

/** Everything that is saved: places and lists. */
public final class Library {
    public final List<Place> places = new ArrayList<>();
    public final List<PlaceList> lists = new ArrayList<>();

    public PlaceList list(String name) {
        for (PlaceList list : lists) {
            if (list.name.equals(name)) return list;
        }
        return null;
    }

    /** Emoji to show on the OSM map: the place's own one, else its list's one; null = stays hidden. */
    public String mapIcon(Place place) {
        if (place.icon != null) return place.icon;
        PlaceList list = place.list == null ? null : list(place.list);
        return list == null ? null : list.icon;
    }

    public int indexOf(Place place) {
        for (int i = 0; i < places.size(); i++) {
            if (places.get(i).sameLocation(place)) return i;
        }
        return -1;
    }
}
