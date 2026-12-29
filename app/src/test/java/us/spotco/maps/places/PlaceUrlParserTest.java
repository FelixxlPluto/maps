package us.spotco.maps.places;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The addresses are modelled on the Google Maps URL format, not recorded from a device. */
public class PlaceUrlParserTest {

    private static final String PLACE = "https://www.google.com/maps/place/K%C3%B6lner+Dom/@50.9400000,6.9500000,17z"
            + "/data=!3m1!4b1!4m6!3m5!1s0x47bf25a5:0x1!8m2!3d50.9412784!4d6.9582686!16zL20?entry=ttu&hl=de";

    @Test
    public void takesPlaceCoordinatesNotMapCenter() {
        PlaceUrlParser.Result r = PlaceUrlParser.parse(PLACE);
        assertEquals(50.9412784, r.lat, 1e-9);
        assertEquals(6.9582686, r.lon, 1e-9);
        assertFalse(r.mapCenterOnly);
        assertEquals("Kölner Dom", r.name);
    }

    @Test
    public void linkDropsTrackingParameters() {
        String link = PlaceUrlParser.parse(PLACE).link;
        assertFalse(link.contains("?"));
        assertTrue(link.contains("!3d50.9412784"));
    }

    @Test
    public void takesLastPairAndNegativeValues() {
        PlaceUrlParser.Result r = PlaceUrlParser.parse(
                "https://www.google.com/maps/place/X/data=!3d1.5!4d2.5!4m2!3d-33.8567!4d-151.2153");
        assertEquals(-33.8567, r.lat, 1e-9);
        assertEquals(-151.2153, r.lon, 1e-9);
    }

    @Test
    public void percentEncodedExclamationMarks() {
        PlaceUrlParser.Result r = PlaceUrlParser.parse("https://www.google.com/maps/place/A/data=%213d50.1%214d6.2");
        assertEquals(50.1, r.lat, 1e-9);
        assertFalse(r.mapCenterOnly);
    }

    @Test
    public void mapCenterIsMarkedAndHasNoLink() {
        PlaceUrlParser.Result r = PlaceUrlParser.parse("https://www.google.com/maps/@50.9375,6.9603,13z");
        assertTrue(r.mapCenterOnly);
        assertNull(r.link);
        assertEquals("", r.name);
    }

    @Test
    public void nothingToSave() {
        assertNull(PlaceUrlParser.parse(null));
        assertNull(PlaceUrlParser.parse("about:blank"));
        assertNull(PlaceUrlParser.parse("https://www.google.com/maps"));
        assertNull(PlaceUrlParser.parse("https://www.google.com/maps/place/X/data=!3d95.0!4d6.0"));
    }

    @Test
    public void foreignAddressesAreRejected() {
        assertNull(PlaceUrlParser.parse("https://google.com.evil.example/maps/@1,2,3z"));
        assertNull(PlaceUrlParser.parse("https://www.google.com@evil.example/maps/@1,2,3z"));
        assertNull(PlaceUrlParser.parse("http://www.google.com/maps/@1,2,3z"));
    }

    @Test
    public void brokenEncodingDoesNotCrash() {
        assertEquals("100%", PlaceUrlParser.parse("https://www.google.com/maps/place/100%/@1.0,2.0,3z").name);
    }
}
