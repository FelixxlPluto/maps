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

/**
 * Places and lists in one GPX file. Every change first reads the file; if it cannot be read,
 * an exception is thrown and nothing is written, so existing data is never overwritten.
 */
public final class PlaceStore {

    private final File file;

    public PlaceStore(File directory) {
        file = new File(directory, "places.gpx");
    }

    public Library load() throws IOException {
        if (!file.exists()) return new Library();
        try (InputStream in = new FileInputStream(file)) {
            return Gpx.read(in);
        }
    }

    /** Write to a temporary file, then swap, so an interrupted save loses nothing. */
    private void save(Library library) throws IOException {
        File temp = new File(file.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(Gpx.write(library).getBytes("UTF-8"));
            out.getFD().sync();
        }
        if (!temp.renameTo(file)) throw new IOException("Could not replace " + file);
    }

    /** @return null if added, otherwise the already saved place at this spot. */
    public Place add(Place place) throws IOException {
        Library library = load();
        int i = library.indexOf(place);
        if (i >= 0) return library.places.get(i);
        library.places.add(place);
        save(library);
        return null;
    }

    /** Adds only what is not there yet; existing places and lists stay as they are. @return new places. */
    public int addAll(Library incoming) throws IOException {
        Library library = load();
        boolean changed = false;
        for (PlaceList list : incoming.lists) {
            if (library.list(list.name) == null) {
                library.lists.add(list);
                changed = true;
            }
        }
        int added = 0;
        for (Place place : incoming.places) {
            if (library.indexOf(place) < 0) {
                library.places.add(place);
                added++;
            }
        }
        if (added > 0 || changed) save(library);
        return added;
    }

    public void edit(Place place, String name, String icon, String list) throws IOException {
        Library library = load();
        int i = library.indexOf(place);
        if (i < 0) return;
        library.places.set(i, library.places.get(i).edited(name, icon, list));
        save(library);
    }

    public void delete(Place place) throws IOException {
        Library library = load();
        int i = library.indexOf(place);
        if (i < 0) return;
        library.places.remove(i);
        save(library);
    }

    /** Creates (oldName == null) or changes a list. @return false if the name is already taken. */
    public boolean saveList(String oldName, String name, String icon) throws IOException {
        Library library = load();
        PlaceList changed = new PlaceList(name, icon);
        if (changed.name.isEmpty() || (!changed.name.equals(oldName) && library.list(changed.name) != null)) return false;
        PlaceList old = oldName == null ? null : library.list(oldName);
        if (old == null) {
            library.lists.add(changed);
        } else {
            library.lists.set(library.lists.indexOf(old), changed);
            move(library, old.name, changed.name);
        }
        save(library);
        return true;
    }

    /** The places of the list are kept. */
    public void deleteList(String name) throws IOException {
        Library library = load();
        PlaceList list = library.list(name);
        if (list == null) return;
        library.lists.remove(list);
        move(library, name, null);
        save(library);
    }

    private static void move(Library library, String from, String to) {
        for (int i = 0; i < library.places.size(); i++) {
            Place p = library.places.get(i);
            if (from.equals(p.list)) library.places.set(i, p.edited(p.name, p.icon, to));
        }
    }
}
