/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 */
package us.spotco.maps.places;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.Collator;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import us.spotco.maps.R;

/** Button and dialogs for saved places. */
public final class PlacesUi {

    /** What the dialogs need from the map. */
    public interface Host {
        String currentUrl();

        void open(String url);
    }

    private static final int REQUEST_EXPORT = 4101;
    private static final int REQUEST_IMPORT = 4102;
    private static final String SOURCE_URL = "https://github.com/FelixxlPluto/maps";

    private final Activity activity;
    private final Host map;
    private final PlaceStore store;

    public PlacesUi(Activity activity, Host map) {
        this.activity = activity;
        this.map = map;
        // "no backup" directory: the list never goes into a cloud backup
        this.store = new PlaceStore(activity.getNoBackupFilesDir());
    }

    public void addButton() {
        float dp = activity.getResources().getDisplayMetrics().density;
        ImageButton button = new ImageButton(activity);
        button.setImageResource(R.drawable.ic_bookmark);
        button.setBackgroundResource(R.drawable.bg_places_button);
        button.setContentDescription(activity.getString(R.string.places_title));
        button.setOnClickListener(v -> showMenu());
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                (int) (44 * dp), (int) (44 * dp), Gravity.START | Gravity.CENTER_VERTICAL);
        params.setMarginStart((int) (6 * dp));
        activity.addContentView(button, params);
    }

    private void showMenu() {
        CharSequence[] items = {activity.getString(R.string.places_save), activity.getString(R.string.places_title)};
        new AlertDialog.Builder(activity)
                .setItems(items, (d, which) -> {
                    if (which == 0) savePlace();
                    else showList();
                })
                .show();
    }

    private void savePlace() {
        PlaceUrlParser.Result found = PlaceUrlParser.parse(map.currentUrl());
        if (found == null) {
            message(activity.getString(R.string.places_none_here));
            return;
        }
        String coordinates = Place.coordinates(found.lat, found.lon);
        String text = found.mapCenterOnly
                ? activity.getString(R.string.places_center_warning) + "\n\n" + coordinates
                : coordinates;
        askName(activity.getString(R.string.places_save), text, found.name, name -> {
            SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            iso.setTimeZone(TimeZone.getTimeZone("UTC"));
            Place existing = store.add(new Place(name, found.lat, found.lon, found.link, iso.format(new Date())));
            toast(existing == null ? activity.getString(R.string.places_saved)
                    : activity.getString(R.string.places_duplicate, existing.name));
        });
    }

    private void showList() {
        List<Place> places;
        try {
            places = store.load();
        } catch (IOException e) {
            message(activity.getString(R.string.places_error));
            return;
        }
        Collator collator = Collator.getInstance();
        Collections.sort(places, (a, b) -> collator.compare(a.name, b.name));
        CharSequence[] names = new CharSequence[places.size()];
        for (int i = 0; i < names.length; i++) names[i] = places.get(i).name;

        AlertDialog.Builder dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.places_title)
                .setPositiveButton(R.string.places_import, (d, w) -> pickFile(Intent.ACTION_OPEN_DOCUMENT, REQUEST_IMPORT))
                .setNegativeButton(R.string.places_export, (d, w) -> pickFile(Intent.ACTION_CREATE_DOCUMENT, REQUEST_EXPORT))
                .setNeutralButton(R.string.places_about, (d, w) -> showAbout());
        // a message would hide the list, so it is only set when there is nothing to list
        if (names.length == 0) dialog.setMessage(R.string.places_empty);
        else dialog.setItems(names, (d, which) -> showActions(places.get(which)));
        dialog.show();
    }

    private void showActions(Place place) {
        CharSequence[] items = {activity.getString(R.string.places_open),
                activity.getString(R.string.places_rename), activity.getString(R.string.places_delete)};
        new AlertDialog.Builder(activity)
                .setTitle(place.name)
                .setItems(items, (d, which) -> {
                    if (which == 0) map.open(place.openUrl());
                    else if (which == 1) rename(place);
                    else confirmDelete(place);
                })
                .show();
    }

    private void rename(Place place) {
        askName(activity.getString(R.string.places_rename), null, place.name, name -> {
            if (!name.trim().isEmpty()) store.rename(place, name);
            showList();
        });
    }

    private void confirmDelete(Place place) {
        new AlertDialog.Builder(activity)
                .setMessage(activity.getString(R.string.places_delete_confirm, place.name))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.places_delete, (d, w) -> {
                    try {
                        store.delete(place);
                        showList();
                    } catch (IOException e) {
                        message(activity.getString(R.string.places_error));
                    }
                })
                .show();
    }

    private interface NameAction {
        void run(String name) throws IOException;
    }

    private void askName(String title, String text, String name, NameAction action) {
        EditText input = new EditText(activity);
        input.setSingleLine(true);
        input.setHint(R.string.places_name_hint);
        input.setText(name);
        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setMessage(text)
                .setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    try {
                        action.run(input.getText().toString());
                    } catch (IOException e) {
                        message(activity.getString(R.string.places_error));
                    }
                })
                .show();
    }

    private void showAbout() {
        new AlertDialog.Builder(activity)
                .setTitle(R.string.app_name)
                .setMessage(R.string.places_about_text)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.places_source, (d, w) -> {
                    try {
                        activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE_URL)));
                    } catch (ActivityNotFoundException e) {
                        toast(activity.getString(R.string.no_app_installed));
                    }
                })
                .show();
    }

    /** The system file dialog needs no storage permission. */
    private void pickFile(String action, int request) {
        Intent intent = new Intent(action);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        if (request == REQUEST_EXPORT) {
            intent.setType("application/gpx+xml");
            intent.putExtra(Intent.EXTRA_TITLE, "ultimate-maps.gpx");
        } else {
            intent.setType("*/*"); // GPX files come with many different types
        }
        try {
            activity.startActivityForResult(intent, request);
        } catch (ActivityNotFoundException e) {
            toast(activity.getString(R.string.no_app_installed));
        }
    }

    /** @return true if the result belonged to export or import. */
    public boolean onActivityResult(int request, int result, Intent data) {
        if (request != REQUEST_EXPORT && request != REQUEST_IMPORT) return false;
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) return true;
        Uri uri = data.getData();
        try {
            if (request == REQUEST_EXPORT) {
                List<Place> places = store.load();
                try (OutputStream out = activity.getContentResolver().openOutputStream(uri, "wt")) {
                    if (out == null) throw new IOException("No output");
                    out.write(Gpx.write(places).getBytes("UTF-8"));
                }
                toast(activity.getString(R.string.places_exported, places.size()));
            } else {
                List<Place> incoming;
                try (InputStream in = activity.getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IOException("No input");
                    incoming = Gpx.read(in);
                }
                int added = store.addAll(incoming);
                message(activity.getString(R.string.places_imported, added, incoming.size() - added));
            }
        } catch (IOException | SecurityException e) {
            message(activity.getString(R.string.places_error));
        }
        return true;
    }

    private void message(String text) {
        new AlertDialog.Builder(activity).setMessage(text).setPositiveButton(android.R.string.ok, null).show();
    }

    private void toast(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_LONG).show();
    }
}
