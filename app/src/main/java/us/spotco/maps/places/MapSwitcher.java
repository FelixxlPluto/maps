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
 * functions of the OpenStreetMap view. While OSM is shown, Google is cut off the network.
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
    private MapCamera lastSeen = new MapCamera(51.2, 10.4, 6);
    private OsmSearch.Hit pin;
    private final List<Place> drawn = new ArrayList<>();
    private final Set<String> hiddenLists = new HashSet<>();
    private boolean hideSingles;
    private int layer;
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
        toggle.setText("OSM");
        toggle.setTextColor(0xFFFFFFFF);
        toggle.setTextSize(14);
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

    private void showOsm() {
        MapCamera position = googlePosition();
        WebView google = host.mapView();
        if (osm == null) {
            // created on first use: OpenStreetMap is not contacted before that
            osm = new OsmMap(activity, this::onMapEvent);
            ((ViewGroup) google.getParent()).addView(osm.view, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        google.getSettings().setBlockNetworkLoads(true);
        google.onPause();
        google.setVisibility(View.GONE);
        osm.view.setVisibility(View.VISIBLE);
        osm.view.onResume();
        openedAt = position != null ? position : lastSeen;
        if (position != null) centre(position.lat, position.lon, position.zoom);
        setState(true);
        refresh();
    }

    /** Back to Google at the position that is visible in OSM. */
    void backToGoogle() {
        osm.view.evaluateJavascript("um.view()", json -> {
            MapCamera now = camera(json);
            boolean moved = now != null && (openedAt == null || !now.isCloseTo(openedAt));
            if (now != null) lastSeen = now;
            showGoogle(moved ? now.googleUrl() : null);
        });
    }

    /** @param url page to open, null to keep the page as it was */
    void showGoogle(String url) {
        WebView google = host.mapView();
        google.getSettings().setBlockNetworkLoads(false);
        google.setVisibility(View.VISIBLE);
        google.onResume();
        osm.view.onPause();
        osm.view.setVisibility(View.GONE);
        removePin();
        setState(false);
        if (url != null) host.open(url);
    }

    private void setState(boolean showingOsm) {
        osmShown = showingOsm;
        toggle.setText(showingOsm ? "G" : "OSM");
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
        if (activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION}, 101);
            toast(R.string.osm_tap_again);
            return;
        }
        openedAt = null;
        osm.run("um.locate()");
    }

    private void chooseLayer() {
        String[] ids = {"standard", "cycle", "hiking"};
        CharSequence[] names = {activity.getString(R.string.osm_layer_standard),
                activity.getString(R.string.osm_layer_cycle), activity.getString(R.string.osm_layer_hiking)};
        new AlertDialog.Builder(activity)
                .setTitle(R.string.osm_layers)
                .setSingleChoiceItems(names, layer, (dialog, which) -> {
                    layer = which;
                    osm.run("um.layer('" + ids[which] + "')");
                    dialog.dismiss();
                })
                .show();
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
