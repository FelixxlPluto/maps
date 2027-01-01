package us.spotco.maps.places;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;

public class MapFilesTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private static byte[] map(int size) {
        byte[] data = new byte[size];
        System.arraycopy("PMTiles".getBytes(), 0, data, 0, 7);
        data[size - 1] = 9;
        return data;
    }

    private static void save(byte[] data, File target, long expected) throws IOException {
        MapFiles.save(new ByteArrayInputStream(data), target, expected, done -> true);
    }

    @Test
    public void storesACompleteMapAndReadsSlices() throws IOException {
        File target = new File(folder.getRoot(), "map");
        save(map(1000), target, 1000);
        assertArrayEquals(Arrays.copyOfRange(map(1000), 0, 7), MapFiles.slice(target, 0, 7));
        assertEquals(2, MapFiles.slice(target, 998, 50).length);
        assertEquals(0, MapFiles.slice(target, 5000, 50).length);
    }

    @Test
    public void brokenDownloadKeepsTheOldMap() throws IOException {
        File target = new File(folder.getRoot(), "map");
        save(map(1000), target, 1000);
        byte[][] bad = {"<html>404</html>".getBytes(), map(500), new byte[1000]};
        for (byte[] data : bad) {
            try {
                save(data, target, 1000);
                fail();
            } catch (IOException expected) {
                assertEquals(1000, Files.readAllBytes(target.toPath()).length);
                assertEquals('P', MapFiles.slice(target, 0, 1)[0]);
                assertFalse(new File(target.getPath() + ".part").exists());
            }
        }
    }

    @Test(expected = IOException.class)
    public void cancelStops() throws IOException {
        MapFiles.save(new ByteArrayInputStream(map(1000)), new File(folder.getRoot(), "m"), -1, done -> false);
    }
}
