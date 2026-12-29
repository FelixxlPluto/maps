package us.spotco.maps.places;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

public class GpxTest {

    private static List<Place> read(String xml) throws IOException {
        return Gpx.read(new ByteArrayInputStream(xml.getBytes("UTF-8")));
    }

    @Test
    public void roundTrip() throws IOException {
        String link = "https://www.google.com/maps/place/A/data=!3d1!4d2";
        Place a = new Place("Café <\"A&B\"> 🍰", 50.9412784, 6.9582686, link, "2026-12-29T12:00:00Z");
        Place b = new Place("Null", 0.00001, -0.00001, null, null);
        List<Place> back = read(Gpx.write(Arrays.asList(a, b)));
        assertEquals(2, back.size());
        assertEquals(a.name, back.get(0).name);
        assertEquals(link, back.get(0).link);
        assertEquals(a.time, back.get(0).time);
        assertEquals(b.lat, back.get(1).lat, 0);
        assertEquals(b.lon, back.get(1).lon, 0);
    }

    @Test
    public void controlCharactersDoNotBreakTheFile() throws IOException {
        Place p = new Place("a\u0001b\uD800c", 1, 2, null, null);
        assertEquals("abc", read(Gpx.write(Arrays.asList(p))).get(0).name);
    }

    @Test
    public void readsForeignGpx() throws IOException {
        List<Place> places = read("<g:gpx xmlns:g=\"http://www.topografix.com/GPX/1/1\" version=\"1.1\">"
                + "<g:metadata><g:name>File</g:name></g:metadata>"
                + "<g:wpt lat=\"1\" lon=\"2\"><g:ele>3</g:ele><g:name>One</g:name>"
                + "<g:link href=\"https://evil.example/x\"/><g:extensions><g:name>no</g:name></g:extensions></g:wpt>"
                + "<g:wpt lat=\"3\" lon=\"4\"/>"
                + "<g:wpt lat=\"x\" lon=\"4\"/><g:wpt lat=\"99\" lon=\"4\"/></g:gpx>");
        assertEquals(2, places.size());
        assertEquals("One", places.get(0).name);
        assertNull(places.get(0).link);
        assertEquals("3.0, 4.0", places.get(1).name);
    }

    @Test(expected = IOException.class)
    public void rejectsDoctype() throws IOException {
        read("<!DOCTYPE gpx [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><gpx/>");
    }

    @Test(expected = IOException.class)
    public void rejectsBrokenFile() throws IOException {
        read("<gpx><wpt lat=\"1\" lon=\"2\">");
    }

    @Test(expected = IOException.class)
    public void rejectsOtherXml() throws IOException {
        read("<kml/>");
    }
}
