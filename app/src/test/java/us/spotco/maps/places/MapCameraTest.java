package us.spotco.maps.places;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MapCameraTest {

    @Test
    public void readsGooglePosition() {
        MapCamera c = MapCamera.fromGoogle("https://www.google.com/maps/place/X/@50.9375,6.9603,13.5z/data=!3m1", 700);
        assertEquals(50.9375, c.lat, 0);
        assertEquals(6.9603, c.lon, 0);
        assertEquals(13.5, c.zoom, 0);
        assertNull(MapCamera.fromGoogle("https://www.google.com/maps", 700));
        assertNull(MapCamera.fromGoogle(null, 700));
    }

    @Test
    public void satelliteHeightBecomesZoom() {
        // about 1 m per dp at the equator is zoom 17.3
        MapCamera c = MapCamera.fromGoogle("https://www.google.com/maps/@0,0,700m/data=!3m1!1e3", 700);
        assertEquals(17.26, c.zoom, 0.01);
    }

    @Test
    public void buildsGoogleAddressThatReadsBack() {
        MapCamera c = new MapCamera(-33.85671234, 151.21530001, 16.25);
        assertEquals("https://www.google.com/maps/@-33.8567123,151.2153,16.25z", c.googleUrl());
        assertTrue(c.isCloseTo(MapCamera.fromGoogle(c.googleUrl(), 700)));
    }

    @Test
    public void noticesMovement() {
        MapCamera c = new MapCamera(50, 6, 15);
        assertTrue(c.isCloseTo(new MapCamera(50.00001, 6.00001, 15.25)));
        assertFalse(c.isCloseTo(new MapCamera(50, 6.01, 15)));
        assertFalse(c.isCloseTo(new MapCamera(50, 6, 17)));
    }
}
