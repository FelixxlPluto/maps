/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 */
package us.spotco.maps.places;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import us.spotco.maps.R;

/**
 * Switches between Google Maps and OpenStreetMap at the same position and holds the
 * functions of the OpenStreetMap view. Google is a guest: leaving it unloads the page and deletes
 * cookies and site storage, so every visit starts fresh.
 */
final class MapSwitcher {

    /** A position that the save button can use. */
    static final class Spot {
        final String name;
        final double lat;
        final double lon;
        final boolean mapCenter;

        Spot(String name, double lat, double lon, boolean mapCenter) {
            this.name = name;
            this.lat = lat;
            this.lon = lon;
            this.mapCenter = mapCenter;
        }
    }

    interface SpotResult {
        void accept(Spot spot);
    }

    private final Activity activity;
    private final PlacesUi.Host host;
    private final PlacesUi ui;
    private OsmMap osm;
    private boolean osmShown;
    /** Position when OSM was opened, to leave Google's page as it was if nothing moved. */
    private MapCamera openedAt;
    /** Where the OSM view was last left; it starts with the same overview as the page. */
    private MapCamera lastSeen = new MapCamera(50.9413, 6.9583, 12);
    private OsmSearch.Hit pin;
    private String lastGoogleUrl;
    private boolean clearHistoryWhenLoaded;
    private final List<Place> drawn = new ArrayList<>();
    private final Set<String> hiddenLists = new HashSet<>();
    private boolean hideSingles;
    /** "offline", one of the online styles, or null while nothing is chosen. */
    private String style;
    /** The answer to "may Google have the location?", for one visit. */
    private Boolean googleMayLocate;
    private LinearLayout tools;
    private TextView toggle;

    MapSwitcher(Activity activity, PlacesUi.Host host, PlacesUi ui) {
        this.activity = activity;
        this.host = host;
        this.ui = ui;
    }

    boolean isOsm() {
        return osmShown;
    }

    void addButtons() {
        toggle = new TextView(activity);
        toggle.setText(R.string.own_map_button);
        toggle.setTextColor(0xFFFFFFFF);
        toggle.setTextSize(12);
        toggle.setTypeface(Typeface.DEFAULT_BOLD);
        toggle.setGravity(Gravity.CENTER);
        toggle.setBackgroundResource(R.drawable.bg_places_button);
        toggle.setContentDescription(activity.getString(R.string.osm_switch));
        toggle.setOnClickListener(v -> {
            if (osmShown) backToGoogle();
            else showOsm();
        });
        FrameLayout.LayoutParams right = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.END | Gravity.BOTTOM);
        right.bottomMargin = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.2);
        right.setMarginEnd(dp(6));
        activity.addContentView(toggle, right);

        tools = new LinearLayout(activity);
        tools.setOrientation(LinearLayout.VERTICAL);
        tool(R.drawable.ic_search, R.string.osm_search, v -> search());
        tool(R.drawable.ic_locate, R.string.osm_locate, v -> locate());
        tool(R.drawable.ic_layers, R.string.osm_layers, v -> chooseLayer());
        tool(R.drawable.ic_filter, R.string.osm_filter, v -> chooseFilter());
        tools.setVisibility(View.GONE);
        FrameLayout.LayoutParams left = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START | Gravity.CENTER_VERTICAL);
        left.setMarginStart(dp(6));
        activity.addContentView(tools, left);
    }

    private void tool(int icon, int label, View.OnClickListener action) {
        ImageButton button = new ImageButton(activity);
        button.setImageResource(icon);
        button.setBackgroundResource(R.drawable.bg_places_button);
        button.setContentDescription(activity.getString(label));
        button.setOnClickListener(action);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(44), dp(44));
        params.topMargin = dp(10);
        tools.addView(button, params);
    }

    private int dp(int value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density);
    }

    // ---- switching

    private MapCamera googlePosition() {
        WebView google = host.mapView();
        return MapCamera.fromGoogle(google.getUrl(),
                google.getHeight() / activity.getResources().getDisplayMetrics().density);
    }

    boolean cameFromGoogle() {
        return lastGoogleUrl != null;
    }

    void showOsm() {
        MapCamera position = googlePosition();
        WebView google = host.mapView();
        boolean first = osm == null;
        if (first) {
            // created on first use: OpenStreetMap is not contacted before that
            osm = new OsmMap(activity, this::onMapEvent);
            ((ViewGroup) google.getParent()).addView(osm.view, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        String url = google.getUrl();
        if (url != null && url.startsWith("https://")) lastGoogleUrl = url;
        // block first, so the leaving page cannot send anything any more
        google.getSettings().setBlockNetworkLoads(true);
        google.loadUrl("about:blank");
        google.onPause();
        google.setVisibility(View.GONE);
        forgetGoogle();
        osm.view.setVisibility(View.VISIBLE);
        osm.view.onResume();
        if (first) lastSeen = loadView();
        openedAt = position != null ? position : lastSeen;
        centre(openedAt.lat, openedAt.lon, openedAt.zoom);
        setState(true);
        refresh();
        if (style == null) {
            if (MapDownloads.best(activity) != null) applyStyle("offline");
            else askFirstMap();
        }
    }

    /** Back to Google at the position that is visible in OSM. */
    void backToGoogle() {
        osm.view.evaluateJavascript("um.view()", json -> {
            MapCamera now = camera(json);
            boolean moved = now != null && (lastGoogleUrl == null || openedAt == null || !now.isCloseTo(openedAt));
            if (now != null) lastSeen = now;
            showGoogle(moved ? now.googleUrl() : null);
        });
    }

    void askGoogleLocation(String origin, GeolocationPermissions.Callback callback) {
        if (googleMayLocate != null) {
            callback.invoke(origin, googleMayLocate, false);
            return;
        }
        new AlertDialog.Builder(activity)
                .setMessage(R.string.google_location_ask)
                .setNegativeButton(R.string.answer_no, (d, w) -> {
                    googleMayLocate = false;
                    callback.invoke(origin, false, false);
                })
                .setPositiveButton(R.string.answer_yes, (d, w) -> {
                    googleMayLocate = true;
                    if (!hasLocationPermission()) requestLocationPermission();
                    callback.invoke(origin, true, false);
                })
                .setOnCancelListener(d -> callback.invoke(origin, false, false))
                .show();
    }

    private boolean hasLocationPermission() {
        return activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestLocationPermission() {
        activity.requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION}, 101);
    }

    private void forgetGoogle() {
        googleMayLocate = null;
        CookieManager.getInstance().removeAllCookies(null);
        CookieManager.getInstance().setCookie(".google.com", "SOCS=CAI;"); // as at app start: no consent page
        WebStorage.getInstance().deleteAllData();
    }

    /** The empty page in between must not be reachable with the back key. */
    void onGooglePageFinished(WebView view, String url) {
        if (clearHistoryWhenLoaded && url.startsWith("https://")) {
            view.clearHistory();
            clearHistoryWhenLoaded = false;
        }
    }

    /** @param url page to open, null for the one that was shown before */
    void showGoogle(String url) {
        WebView google = host.mapView();
        google.getSettings().setBlockNetworkLoads(false);
        google.setVisibility(View.VISIBLE);
        google.onResume();
        osm.view.onPause();
        osm.view.setVisibility(View.GONE);
        removePin();
        setState(false);
        clearHistoryWhenLoaded = true;
        if (url == null) url = lastGoogleUrl != null ? lastGoogleUrl : "https://www.google.com/maps";
        host.open(url);
    }

    private void setState(boolean showingOsm) {
        osmShown = showingOsm;
        toggle.setText(showingOsm ? "G" : activity.getString(R.string.own_map_button));
        tools.setVisibility(showingOsm ? View.VISIBLE : View.GONE);
    }

    private static MapCamera camera(String json) {
        try {
            JSONArray view = new JSONArray(json);
            return new MapCamera(view.getDouble(0), view.getDouble(1), view.getDouble(2));
        } catch (JSONException e) {
            return null;
        }
    }

    private void centre(double lat, double lon, double zoom) {
        osm.run("um.show(" + lat + "," + lon + "," + zoom + ")");
    }

    // ---- saved places on the map

    /** Draws the saved places that have an emoji (their own or their list's) and are not filtered. */
    void refresh() {
        if (!osmShown) return;
        Library library = ui.loadOrNull();
        if (library == null) return;
        drawn.clear();
        JSONArray markers = new JSONArray();
        for (Place place : library.places) {
            String icon = library.mapIcon(place);
            boolean hidden = place.list == null ? hideSingles : hiddenLists.contains(place.list);
            if (icon == null || hidden) continue;
            drawn.add(place);
            try {
                markers.put(new JSONArray().put(place.lat).put(place.lon).put(icon));
            } catch (JSONException e) {
                throw new IllegalStateException(e); // coordinates are always finite
            }
        }
        osm.run("um.markers(" + markers + ")");
    }

    /** Moves the OSM view to a saved place; a pin marks places without an emoji. */
    void goTo(Place place) {
        openedAt = null; // the position has changed for sure
        centre(place.lat, place.lon, 17);
        removePin();
        for (Place marker : drawn) {
            if (marker.sameLocation(place)) return;
        }
        osm.run("um.pin(" + place.lat + "," + place.lon + ")");
    }

    private void onMapEvent(String message) {
        String[] parts = message.split("/");
        try {
            if (parts[0].equals("marker")) {
                int index = Integer.parseInt(parts[1]);
                if (index >= 0 && index < drawn.size()) ui.showMarkerMenu(drawn.get(index));
            } else if (parts[0].equals("hold")) {
                double lat = Double.parseDouble(parts[1]);
                double lon = Double.parseDouble(parts[2]);
                if (Place.validCoordinates(lat, lon)) ui.saveSpot(new Spot("", lat, lon, false));
            } else if (parts[0].equals("pin") && pin != null) {
                ui.saveSpot(new Spot(pin.name, pin.lat, pin.lon, false));
            } else if (parts[0].equals("moved")) {
                saveView(message.substring("moved/".length()));
            } else if (parts[0].equals("nolocation")) {
                toast(R.string.osm_no_location);
            }
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException ignored) {
            // not a message of our page
        }
    }

    /** What the save button stores while OSM is shown: the search result, else the middle. */
    void currentSpot(SpotResult result) {
        if (pin != null) {
            result.accept(new Spot(pin.name, pin.lat, pin.lon, false));
            return;
        }
        osm.view.evaluateJavascript("um.view()", json -> {
            MapCamera now = camera(json);
            if (now != null) result.accept(new Spot("", now.lat, now.lon, true));
        });
    }

    void removePin() {
        pin = null;
        if (osm != null) osm.run("um.unpin()");
    }

    // ---- tools

    private void locate() {
        if (!hasLocationPermission()) {
            requestLocationPermission();
            toast(R.string.osm_tap_again);
            return;
        }
        openedAt = null;
        osm.run("um.locate()");
    }

    // ---- map style and offline maps

    private void applyStyle(String name) {
        style = name;
        if (name.equals("offline")) osm.run("um.offline('" + MapDownloads.best(activity) + "')");
        else osm.run("um.online('" + name + "')");
    }

    private void askFirstMap() {
        new AlertDialog.Builder(activity)
                .setTitle(R.string.own_map_title)
                .setMessage(R.string.own_map_none)
                .setPositiveButton(R.string.download_koeln, (d, w) -> downloadMap("koeln"))
                .setNeutralButton(R.string.own_map_online, (d, w) -> applyStyle("standard"))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void downloadMap(String id) {
        MapDownloads.download(activity, id, () -> applyStyle("offline"));
    }

    private void chooseLayer() {
        String[] ids = {"offline", "standard", "cycle", "hiking"};
        int[] names = {R.string.osm_layer_offline, R.string.osm_layer_standard,
                R.string.osm_layer_cycle, R.string.osm_layer_hiking};
        CharSequence[] items = new CharSequence[ids.length + 1];
        for (int i = 0; i < ids.length; i++) {
            items[i] = (ids[i].equals(style) ? "●  " : "○  ") + activity.getString(names[i]);
        }
        items[ids.length] = activity.getString(R.string.maps_manage);
        new AlertDialog.Builder(activity)
                .setTitle(R.string.osm_layers)
                .setItems(items, (dialog, which) -> {
                    if (which == ids.length) manageMaps();
                    else if (which == 0 && MapDownloads.best(activity) == null) askFirstMap();
                    else applyStyle(ids[which]);
                })
                .show();
    }

    private void manageMaps() {
        CharSequence[] items = new CharSequence[MapDownloads.IDS.length];
        for (int i = 0; i < items.length; i++) {
            java.io.File file = MapDownloads.file(activity, MapDownloads.IDS[i]);
            String name = activity.getString(MapDownloads.NAMES[i]);
            items[i] = file.exists()
                    ? activity.getString(R.string.maps_stored, name, file.length() / 1000000)
                    : activity.getString(R.string.maps_download, name);
        }
        new AlertDialog.Builder(activity)
                .setTitle(R.string.maps_manage)
                .setItems(items, (dialog, which) -> {
                    String id = MapDownloads.IDS[which];
                    if (!MapDownloads.file(activity, id).exists()) downloadMap(id);
                    else askDelete(id, activity.getString(MapDownloads.NAMES[which]));
                })
                .show();
    }

    private void askDelete(String id, String name) {
        new AlertDialog.Builder(activity)
                .setMessage(activity.getString(R.string.places_delete_confirm, name))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.places_delete, (d, w) -> {
                    if (!MapDownloads.file(activity, id).delete()) return;
                    if (!"offline".equals(style)) return;
                    if (MapDownloads.best(activity) != null) {
                        applyStyle("offline");
                    } else {
                        style = null;
                        askFirstMap();
                    }
                })
                .show();
    }

    /** Where the own map was last, so that it opens there again. Stays out of backups. */
    private void saveView(String view) {
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(
                new java.io.File(activity.getNoBackupFilesDir(), "lastview"))) {
            out.write(view.getBytes("UTF-8"));
        } catch (IOException ignored) {
            // only a convenience
        }
    }

    private MapCamera loadView() {
        try {
            java.io.File file = new java.io.File(activity.getNoBackupFilesDir(), "lastview");
            String[] parts = new String(MapFiles.slice(file, 0, 100), "UTF-8").split("/");
            return new MapCamera(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]),
                    Double.parseDouble(parts[2]));
        } catch (IOException | NumberFormatException | ArrayIndexOutOfBoundsException e) {
            return lastSeen;
        }
    }

    private void chooseFilter() {
        Library library = ui.loadOrNull();
        if (library == null) return;
        List<String> lists = new ArrayList<>();
        List<CharSequence> labels = new ArrayList<>();
        for (PlaceList list : library.lists) {
            lists.add(list.name);
            labels.add(list.icon == null ? list.name : list.icon + " " + list.name);
        }
        labels.add(activity.getString(R.string.osm_filter_singles));
        boolean[] visible = new boolean[labels.size()];
        for (int i = 0; i < lists.size(); i++) visible[i] = !hiddenLists.contains(lists.get(i));
        visible[lists.size()] = !hideSingles;
        new AlertDialog.Builder(activity)
                .setTitle(R.string.osm_filter)
                .setMultiChoiceItems(labels.toArray(new CharSequence[0]), visible,
                        (dialog, which, checked) -> visible[which] = checked)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    hiddenLists.clear();
                    for (int i = 0; i < lists.size(); i++) if (!visible[i]) hiddenLists.add(lists.get(i));
                    hideSingles = !visible[lists.size()];
                    refresh();
                })
                .show();
    }

    private void search() {
        EditText input = new EditText(activity);
        input.setSingleLine(true);
        input.setHint(R.string.osm_search_hint);
        new AlertDialog.Builder(activity)
                .setTitle(R.string.osm_search)
                .setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String query = input.getText().toString().trim();
                    if (!query.isEmpty()) search(query);
                })
                .show();
    }

    private void search(String query) {
        osm.view.evaluateJavascript("um.view()", json -> {
            MapCamera around = camera(json);
            new Thread(() -> {
                try {
                    List<OsmSearch.Hit> hits = OsmSearch.search(query, around);
                    activity.runOnUiThread(() -> showHits(hits));
                } catch (IOException e) {
                    activity.runOnUiThread(() -> toast(R.string.osm_search_failed));
                }
            }).start();
        });
    }

    private void showHits(List<OsmSearch.Hit> hits) {
        if (activity.isFinishing() || !osmShown) return;
        if (hits.isEmpty()) {
            toast(R.string.osm_no_results);
            return;
        }
        CharSequence[] names = new CharSequence[hits.size()];
        for (int i = 0; i < names.length; i++) names[i] = hits.get(i).name;
        new AlertDialog.Builder(activity)
                .setItems(names, (dialog, which) -> {
                    OsmSearch.Hit hit = hits.get(which);
                    openedAt = null;
                    centre(hit.lat, hit.lon, 17);
                    // the first part of the long name is what one would call the place
                    pin = new OsmSearch.Hit(hit.name.split(",")[0], hit.lat, hit.lon);
                    osm.run("um.pin(" + hit.lat + "," + hit.lon + ")");
                })
                .show();
    }

    /** Hands the place to a navigation app of the user's choice; needs no network here. */
    void navigate(Place place) {
        String position = Place.decimal(place.lat) + "," + Place.decimal(place.lon);
        Intent intent = new Intent(Intent.ACTION_VIEW,
                Uri.parse("geo:" + position + "?q=" + position + "(" + Uri.encode(place.name) + ")"));
        try {
            activity.startActivity(Intent.createChooser(intent, activity.getString(R.string.places_navigate)));
        } catch (ActivityNotFoundException e) {
            toast(R.string.no_app_installed);
        }
    }

    private void toast(int text) {
        Toast.makeText(activity, text, Toast.LENGTH_LONG).show();
    }
}
