/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 */
package us.spotco.maps.places;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Saved places in one GPX file. Every change first reads the file; if it cannot be read,
 * an exception is thrown and nothing is written, so existing data is never overwritten.
 */
public final class PlaceStore {

    private final File file;

    public PlaceStore(File directory) {
        file = new File(directory, "places.gpx");
    }

    public List<Place> load() throws IOException {
        if (!file.exists()) return new ArrayList<>();
        try (InputStream in = new FileInputStream(file)) {
            return Gpx.read(in);
        }
    }

    /** Write to a temporary file, then swap, so an interrupted save loses nothing. */
    private void save(List<Place> places) throws IOException {
        File temp = new File(file.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(Gpx.write(places).getBytes("UTF-8"));
            out.getFD().sync();
        }
        if (!temp.renameTo(file)) throw new IOException("Could not replace " + file);
    }

    /** @return null if added, otherwise the already saved place at this spot. */
    public Place add(Place place) throws IOException {
        List<Place> places = load();
        int i = indexOf(places, place);
        if (i >= 0) return places.get(i);
        places.add(place);
        save(places);
        return null;
    }

    /** Adds only places whose spot is not saved yet. @return number of added places. */
    public int addAll(List<Place> incoming) throws IOException {
        List<Place> places = load();
        int added = 0;
        for (Place place : incoming) {
            if (indexOf(places, place) < 0) {
                places.add(place);
                added++;
            }
        }
        if (added > 0) save(places);
        return added;
    }

    public void rename(Place place, String name) throws IOException {
        List<Place> places = load();
        int i = indexOf(places, place);
        if (i < 0) return;
        places.set(i, places.get(i).withName(name));
        save(places);
    }

    public void delete(Place place) throws IOException {
        List<Place> places = load();
        int i = indexOf(places, place);
        if (i < 0) return;
        places.remove(i);
        save(places);
    }

    private static int indexOf(List<Place> places, Place place) {
        for (int i = 0; i < places.size(); i++) {
            if (places.get(i).sameLocation(place)) return i;
        }
        return -1;
    }
}
