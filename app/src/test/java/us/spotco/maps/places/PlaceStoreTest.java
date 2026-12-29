package us.spotco.maps.places;

import static org.junit.Assert.assertEquals;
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
        assertEquals("A", new PlaceStore(folder.getRoot()).load().get(0).name);
    }

    @Test
    public void importAddsNoDuplicatesAndOverwritesNothing() throws IOException {
        PlaceStore store = new PlaceStore(folder.getRoot());
        store.add(place("Mine", 1));
        int added = store.addAll(Arrays.asList(place("Other name", 1.0000001), place("B", 2), place("B again", 2)));
        assertEquals(1, added);
        assertEquals(2, store.load().size());
        assertEquals("Mine", store.load().get(0).name);
        assertEquals(0, store.addAll(store.load()));
    }

    @Test
    public void addRenameDelete() throws IOException {
        PlaceStore store = new PlaceStore(folder.getRoot());
        assertNull(store.add(place("A", 1)));
        assertNotNull(store.add(place("A2", 1)));
        store.rename(place("?", 1), "New");
        assertEquals("New", store.load().get(0).name);
        store.delete(place("?", 1));
        assertEquals(0, store.load().size());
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
