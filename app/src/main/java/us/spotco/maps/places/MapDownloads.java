/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 */
package us.spotco.maps.places;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.view.WindowManager;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

import us.spotco.maps.R;

/**
 * The offline maps: which are on the phone, downloading them from the releases of the
 * project on GitHub, and deleting. Downloads only start when the user taps.
 */
final class MapDownloads {

    static final String[] IDS = {"koeln", "nrw"};
    static final int[] NAMES = {R.string.region_koeln, R.string.region_nrw};
    private static final String SOURCE = "https://github.com/FelixxlPluto/maps/releases/download/karten/";

    private MapDownloads() {
    }

    static File file(Context context, String id) {
        return new File(context.getNoBackupFilesDir(), "karte-" + id + ".pmtiles");
    }

    /** The largest map on the phone, or null. */
    static String best(Context context) {
        if (file(context, "nrw").exists()) return "nrw";
        return file(context, "koeln").exists() ? "koeln" : null;
    }

    /** Shows the progress; done runs on the UI thread after success. */
    static void download(Activity activity, String id, Runnable done) {
        boolean[] cancelled = {false};
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.download_title)
                .setMessage(R.string.download_start)
                .setCancelable(false)
                .setNegativeButton(android.R.string.cancel, (d, w) -> cancelled[0] = true)
                .show();
        if (dialog.getWindow() != null) dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        new Thread(() -> {
            boolean ok = false;
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(SOURCE + "karte-" + id + ".pmtiles").openConnection();
                connection.setRequestProperty("User-Agent", "UltimateMaps");
                connection.setRequestProperty("Accept-Encoding", "identity");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(30000);
                if (connection.getResponseCode() != 200) throw new IOException("HTTP " + connection.getResponseCode());
                long size = connection.getContentLength();
                long[] shown = {0};
                try (InputStream in = connection.getInputStream()) {
                    MapFiles.save(in, file(activity, id), size, bytes -> {
                        if (bytes - shown[0] > 512 * 1024) {
                            shown[0] = bytes;
                            activity.runOnUiThread(() -> dialog.setMessage(
                                    activity.getString(R.string.download_progress, bytes / 1000000, size / 1000000)));
                        }
                        return !cancelled[0];
                    });
                }
                ok = true;
            } catch (IOException e) {
                ok = false;
            } finally {
                if (connection != null) connection.disconnect();
            }
            boolean success = ok;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                dialog.dismiss();
                if (success) done.run();
                else if (!cancelled[0]) Toast.makeText(activity, R.string.download_failed, Toast.LENGTH_LONG).show();
            });
        }).start();
    }
}
