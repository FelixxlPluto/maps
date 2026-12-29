package us.spotco.maps.places;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class MapCameraTest {

    @Test
    public void readsMiddleAndZoom() {
        MapCamera c = MapCamera.parse("https://www.google.com/maps/@50.9375,6.9603,13.5z?entry=ttu");
        assertEquals(50.9375, c.lat, 0);
        assertEquals(6.9603, c.lon, 0);
        assertEquals(13.5, c.zoom, 0);
        assertEquals(17, MapCamera.parse("https://www.google.com/maps/place/X/@1,2,17z/data=!3m1").zoom, 0);
    }

    @Test
    public void unsupportedViewsShowNothing() {
        assertNull(MapCamera.parse(null));
        assertNull(MapCamera.parse("https://www.google.com/maps"));
        assertNull(MapCamera.parse("https://www.google.com/maps/@50.9,6.9,850m/data=!3m1!1e3"));
        assertNull(MapCamera.parse("https://www.google.com/maps/@50.9,6.9,17z,45h"));
        assertNull(MapCamera.parse("https://www.google.com/maps/@50.9,6.9,3a,75y,90t/data=!3m6"));
    }

    @Test
    public void pointsAreProjectedAroundTheMiddle() {
        MapCamera c = MapCamera.parse("https://www.google.com/maps/@0,179.999,10z");
        double onePixel = 360.0 / (256 * 1024);
        assertEquals(0, c.offset(0, 179.999)[0], 1e-6);
        assertEquals(0, c.offset(0, 179.999)[1], 1e-6);
        assertEquals(1, c.offset(0, 179.999 + onePixel)[0], 1e-6);
        assertEquals(-1, c.offset(onePixel, 179.999)[1], 1e-6);
        // across the date line the short way is taken
        assertEquals(0.002 / onePixel, c.offset(0, -179.999)[0], 1e-6);
    }

    @Test
    public void onlyOneEmojiIsKept() {
        assertEquals("🍕", Place.firstEmoji(" 🍕🍺 "));
        assertEquals("👍🏽", Place.firstEmoji("👍🏽x"));
        assertEquals("👨‍👩‍👧", Place.firstEmoji("👨‍👩‍👧"));
        assertEquals("🇩🇪", Place.firstEmoji("🇩🇪🇫🇷"));
        assertEquals("❤️", Place.firstEmoji("❤️"));
        assertEquals("1️⃣", Place.firstEmoji("1️⃣"));
        assertNull(Place.firstEmoji("abc"));
        assertNull(Place.firstEmoji("7"));
        assertNull(Place.firstEmoji(""));
    }
}
