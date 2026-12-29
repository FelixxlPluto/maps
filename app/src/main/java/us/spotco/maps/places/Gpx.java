/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 */
package us.spotco.maps.places;

import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;

/** GPX 1.1 waypoints: used for the internal file as well as for export and import. */
public final class Gpx {

    private static final int MAX_BYTES = 10 * 1024 * 1024;

    private Gpx() {
    }

    public static String write(List<Place> places) {
        StringBuilder out = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<gpx version=\"1.1\" creator=\"Ultimate Maps\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n");
        for (Place p : places) {
            out.append("  <wpt lat=\"").append(Place.decimal(p.lat)).append("\" lon=\"").append(Place.decimal(p.lon)).append("\">\n");
            if (p.time != null) out.append("    <time>").append(escape(p.time)).append("</time>\n");
            out.append("    <name>").append(escape(p.name)).append("</name>\n");
            if (p.link != null) out.append("    <link href=\"").append(escape(p.link)).append("\"/>\n");
            out.append("  </wpt>\n");
        }
        return out.append("</gpx>\n").toString();
    }

    private static String escape(String text) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); ) {
            int c = text.codePointAt(i);
            i += Character.charCount(c);
            if (c == '&') out.append("&amp;");
            else if (c == '<') out.append("&lt;");
            else if (c == '>') out.append("&gt;");
            else if (c == '"') out.append("&quot;");
            // characters XML cannot hold are dropped, so the file always stays readable
            else if (c == '\t' || c == '\n' || c == '\r' || (c >= 0x20 && c < 0xD800) || (c >= 0xE000 && c <= 0xFFFD) || c >= 0x10000)
                out.appendCodePoint(c);
        }
        return out.toString();
    }

    /** @throws IOException if this is not a readable GPX file. */
    public static List<Place> read(InputStream in) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n; (n = in.read(buffer)) != -1; ) {
            bytes.write(buffer, 0, n);
            if (bytes.size() > MAX_BYTES) throw new IOException("File too large");
        }
        byte[] data = bytes.toByteArray();
        // GPX never needs a DOCTYPE; refusing it blocks XML entity attacks
        if (new String(data, "ISO-8859-1").replace("\0", "").contains("<!DOCTYPE")) throw new IOException("DOCTYPE not allowed");

        Handler handler = new Handler();
        try {
            SAXParserFactory factory = SAXParserFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.newSAXParser().parse(new ByteArrayInputStream(data), handler);
        } catch (ParserConfigurationException | SAXException e) {
            throw new IOException("Not a valid GPX file", e);
        }
        return handler.places;
    }

    private static final class Handler extends DefaultHandler {
        final List<Place> places = new ArrayList<>();
        private final StringBuilder text = new StringBuilder();
        private int depth;
        private int waypointDepth;
        private String lat, lon, name, time, link;

        @Override
        public InputSource resolveEntity(String publicId, String systemId) {
            return new InputSource(new StringReader(""));
        }

        @Override
        public void startElement(String uri, String localName, String qName, Attributes attributes) throws SAXException {
            depth++;
            if (depth == 1 && !localName.equals("gpx")) throw new SAXException("Not GPX");
            text.setLength(0);
            if (depth == 2 && localName.equals("wpt")) {
                waypointDepth = depth;
                lat = attributes.getValue("lat");
                lon = attributes.getValue("lon");
                name = time = link = null;
            } else if (waypointDepth > 0 && depth == waypointDepth + 1 && localName.equals("link") && link == null) {
                link = attributes.getValue("href");
            }
        }

        @Override
        public void characters(char[] ch, int start, int length) {
            text.append(ch, start, length);
        }

        @Override
        public void endElement(String uri, String localName, String qName) {
            if (waypointDepth > 0 && depth == waypointDepth + 1) {
                if (localName.equals("name")) name = text.toString();
                if (localName.equals("time")) time = text.toString().trim();
            } else if (waypointDepth > 0 && depth == waypointDepth) {
                add();
                waypointDepth = 0;
            }
            depth--;
        }

        private void add() {
            if (lat == null || lon == null) return;
            try {
                double a = Double.parseDouble(lat.trim());
                double o = Double.parseDouble(lon.trim());
                if (Place.validCoordinates(a, o)) places.add(new Place(name, a, o, link, time));
            } catch (NumberFormatException ignored) {
                // waypoint with broken coordinates is skipped
            }
        }
    }
}
