/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 */
package us.spotco.maps.places;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * The OpenStreetMap view: its own WebView with a page that is built from files inside the app.
 * It may only load map images from the servers listed below.
 */
final class OsmMap {

    interface Events {
        /** message without "um://", e.g. "marker/3" */
        void onMapEvent(String message);
    }

    static final String USER_AGENT = "UltimateMaps/1.1 (+https://github.com/FelixxlPluto/maps)";
    // the tile servers need a referrer; nothing is loaded from this address
    private static final String PAGE_ADDRESS = "https://felixxlpluto.github.io/";
    private static final String[] ALLOWED = {
            "https://tile.openstreetmap.org/",
            "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/",
            "https://b.tile-cyclosm.openstreetmap.fr/cyclosm/",
            "https://c.tile-cyclosm.openstreetmap.fr/cyclosm/",
            "https://tile.waymarkedtrails.org/hiking/"};
    private static final String CSP = "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; "
            + "img-src data: https://tile.openstreetmap.org https://*.tile-cyclosm.openstreetmap.fr "
            + "https://tile.waymarkedtrails.org; base-uri 'none'; form-action 'none'";

    final WebView view;
    private final List<String> waiting = new ArrayList<>();
    private boolean ready;

    @SuppressLint("SetJavaScriptEnabled")
    OsmMap(Activity activity, Events events) {
        view = new WebView(activity);
        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true); // only the scripts inside the app, see CSP
        settings.setGeolocationEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setDatabaseEnabled(false);
        settings.setDomStorageEnabled(false);
        settings.setSaveFormData(false);
        settings.setUserAgentString(USER_AGENT);
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, false);

        view.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                boolean granted = activity.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED;
                callback.invoke(origin, granted, false);
            }
        });
        view.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView web, WebResourceRequest request) {
                String url = request.getUrl().toString();
                if (url.startsWith("data:")) return null;
                for (String allowed : ALLOWED) {
                    if (url.startsWith(allowed)) return null;
                }
                return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
            }

            @SuppressWarnings("deprecation") // the newer variant calls this one, and old Android only knows this
            @Override
            public boolean shouldOverrideUrlLoading(WebView web, String url) {
                if (url.startsWith("um://")) {
                    events.onMapEvent(url.substring(5));
                } else if (url.startsWith("https://www.openstreetmap.org/copyright")) {
                    try {
                        activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                    } catch (ActivityNotFoundException ignored) {
                        // no browser installed
                    }
                }
                return true; // the page is never left
            }

            @Override
            public void onPageFinished(WebView web, String url) {
                ready = true;
                for (String script : waiting) web.evaluateJavascript(script, null);
                waiting.clear();
            }
        });
        view.loadDataWithBaseURL(PAGE_ADDRESS, page(activity), "text/html", "utf-8", null);
    }

    private static String page(Activity activity) {
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,user-scalable=no\">"
                + "<meta http-equiv=\"Content-Security-Policy\" content=\"" + CSP + "\"><style>"
                + asset(activity, "osm/leaflet.css") + asset(activity, "osm/map.css")
                + "</style></head><body><div id=\"map\"></div><script>" + asset(activity, "osm/leaflet.js")
                + "</script><script>" + asset(activity, "osm/map.js") + "</script></body></html>";
    }

    private static String asset(Activity activity, String name) {
        try (InputStream in = activity.getAssets().open(name)) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) != -1; ) bytes.write(buffer, 0, n);
            return bytes.toString("UTF-8");
        } catch (IOException e) {
            throw new IllegalStateException("Missing file in the app: " + name, e);
        }
    }

    /** Runs a script now, or as soon as the page is there. */
    void run(String script) {
        if (ready) view.evaluateJavascript(script, null);
        else waiting.add(script);
    }
}
