/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 */
package us.spotco.maps.places;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Address search with Nominatim, the search service of OpenStreetMap. Only runs when the
 * search button is used (their rules forbid search-as-you-type). Call off the main thread.
 */
final class OsmSearch {

    static final class Hit {
        final String name;
        final double lat;
        final double lon;

        Hit(String name, double lat, double lon) {
            this.name = name;
            this.lat = lat;
            this.lon = lon;
        }
    }

    private OsmSearch() {
    }

    /** @param around position whose surroundings are preferred, may be null */
    static List<Hit> search(String query, MapCamera around) throws IOException {
        String address = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=8&q="
                + URLEncoder.encode(query, "UTF-8");
        if (around != null) {
            address += "&viewbox=" + (around.lon - 0.3) + "," + (around.lat + 0.2) + ","
                    + (around.lon + 0.3) + "," + (around.lat - 0.2);
        }
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        try {
            connection.setRequestProperty("User-Agent", OsmMap.USER_AGENT);
            connection.setRequestProperty("Accept-Language", Locale.getDefault().getLanguage());
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            if (connection.getResponseCode() != 200) throw new IOException("HTTP " + connection.getResponseCode());
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (InputStream in = connection.getInputStream()) {
                byte[] buffer = new byte[8192];
                for (int n; (n = in.read(buffer)) != -1; ) {
                    bytes.write(buffer, 0, n);
                    if (bytes.size() > 1024 * 1024) throw new IOException("Answer too large");
                }
            }
            JSONArray results = new JSONArray(bytes.toString("UTF-8"));
            List<Hit> hits = new ArrayList<>();
            for (int i = 0; i < results.length(); i++) {
                JSONObject result = results.getJSONObject(i);
                hits.add(new Hit(result.getString("display_name"),
                        Double.parseDouble(result.getString("lat")), Double.parseDouble(result.getString("lon"))));
            }
            return hits;
        } catch (JSONException | NumberFormatException e) {
            throw new IOException("Unreadable answer", e);
        } finally {
            connection.disconnect();
        }
    }
}
