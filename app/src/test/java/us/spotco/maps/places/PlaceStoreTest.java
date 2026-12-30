package us.spotco.maps.places;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;

public class PlaceStoreTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private static Place place(String name, double lat) {
        return new Place(name, lat, 6.0, null, null);
    }

    @Test
    public void survivesRestart() throws IOException {
        new PlaceStore(folder.getRoot()).add(place("A", 1));
        assertEquals("A", new PlaceStore(folder.getRoot()).load().places.get(0).name);
    }

    @Test
    public void importAddsNoDuplicatesAndOverwritesNothing() throws IOException {
        PlaceStore store = new PlaceStore(folder.getRoot());
        store.add(place("Mine", 1));
        Library incoming = new Library();
        incoming.places.addAll(Arrays.asList(place("Other name", 1.0000001), place("B", 2), place("B again", 2)));
        int added = store.addAll(incoming);
        assertEquals(1, added);
        assertEquals(2, store.load().places.size());
        assertEquals("Mine", store.load().places.get(0).name);
        assertEquals(0, store.addAll(store.load()));
    }

    @Test
    public void addRenameDelete() throws IOException {
        PlaceStore store = new PlaceStore(folder.getRoot());
        assertNull(store.add(place("A", 1)));
        assertNotNull(store.add(place("A2", 1)));
        store.edit(place("?", 1), "New", null, null);
        assertEquals("New", store.load().places.get(0).name);
        store.delete(place("?", 1));
        assertEquals(0, store.load().places.size());
    }

    @Test
    public void onlyPlacesWithAnIconOrListIconGoOnTheMap() throws IOException {
        PlaceStore store = new PlaceStore(folder.getRoot());
        store.saveList(null, "Food", "🍕");
        store.add(new Place("in list", 1, 6, null, null, null, "Food"));
        store.add(new Place("own", 2, 6, null, null, "☕", null));
        store.add(place("hidden", 3));
        Library library = store.load();
        assertEquals("🍕", library.mapIcon(library.places.get(0)));
        assertEquals("☕", library.mapIcon(library.places.get(1)));
        assertNull(library.mapIcon(library.places.get(2)));
    }

    @Test
    public void renamingAndDeletingAListKeepsItsPlaces() throws IOException {
        PlaceStore store = new PlaceStore(folder.getRoot());
        assertTrue(store.saveList(null, "Old", null));
        assertTrue(store.saveList(null, "Other", null));
        store.add(new Place("A", 1, 6, null, null, null, "Old"));
        assertFalse(store.saveList("Old", "Other", null));
        assertTrue(store.saveList("Old", "New", "⭐"));
        assertEquals("New", store.load().places.get(0).list);
        store.deleteList("New");
        assertEquals(1, store.load().places.size());
        assertNull(store.load().places.get(0).list);
    }

    @Test
    public void importDoesNotChangeAnExistingList() throws IOException {
        PlaceStore store = new PlaceStore(folder.getRoot());
        store.saveList(null, "Food", "🍕");
        Library incoming = new Library();
        incoming.lists.add(new PlaceList("Food", "🍺"));
        incoming.lists.add(new PlaceList("Bars", "🍺"));
        store.addAll(incoming);
        assertEquals("🍕", store.load().list("Food").icon);
        assertEquals("🍺", store.load().list("Bars").icon);
    }

    @Test
    public void damagedFileIsNeverOverwritten() throws IOException {
        File file = new File(folder.getRoot(), "places.gpx");
        Files.write(file.toPath(), "damaged".getBytes("UTF-8"));
        try {
            new PlaceStore(folder.getRoot()).add(place("A", 1));
            fail();
        } catch (IOException expected) {
            assertEquals("damaged", new String(Files.readAllBytes(file.toPath()), "UTF-8"));
        }
    }
}
