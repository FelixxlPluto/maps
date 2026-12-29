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
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.Collator;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import us.spotco.maps.R;

/** Buttons and dialogs for saved places and lists, and the emojis on the map. */
public final class PlacesUi {

    /** What this needs from the map. */
    public interface Host {
        String currentUrl();

        void open(String url);

        View mapView();
    }

    private static final int REQUEST_EXPORT = 4101;
    private static final int REQUEST_IMPORT = 4102;
    private static final String SOURCE_URL = "https://github.com/FelixxlPluto/maps";
    private static final String[] QUICK_ICONS = {"⭐", "❤️", "🍕", "☕", "🍺", "🏠", "🏖️", "🥾", "🛒", "📷"};

    private final Activity activity;
    private final Host host;
    private final PlaceStore store;
    private MarkerOverlay markers;

    public PlacesUi(Activity activity, Host host) {
        this.activity = activity;
        this.host = host;
        // "no backup" directory: the list never goes into a cloud backup
        this.store = new PlaceStore(activity.getNoBackupFilesDir());
    }

    /** Puts the emojis and the two buttons on top of the map. */
    public void addControls() {
        markers = new MarkerOverlay(activity, host);
        activity.addContentView(markers, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        host.mapView().setOnTouchListener((view, event) -> {
            markers.onMapTouch(event);
            return false; // the map still handles the touch
        });

        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.VERTICAL);
        buttons.addView(button(R.drawable.ic_bookmark, R.string.places_save, v -> savePlace()));
        View list = button(R.drawable.ic_list, R.string.places_title, v -> showOverview());
        ((LinearLayout.LayoutParams) list.getLayoutParams()).topMargin = dp(10);
        buttons.addView(list);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.TOP);
        params.topMargin = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.22);
        params.setMarginEnd(dp(6));
        activity.addContentView(buttons, params);
        refreshMarkers();
    }

    private View button(int icon, int label, View.OnClickListener action) {
        ImageButton button = new ImageButton(activity);
        button.setImageResource(icon);
        button.setBackgroundResource(R.drawable.bg_places_button);
        button.setContentDescription(activity.getString(label));
        button.setOnClickListener(action);
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        return button;
    }

    private int dp(int value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density);
    }

    private void refreshMarkers() {
        try {
            markers.show(store.load());
        } catch (IOException e) {
            markers.show(new Library());
        }
    }

    // ---- saving and editing a place

    private void savePlace() {
        PlaceUrlParser.Result found = PlaceUrlParser.parse(host.currentUrl());
        if (found == null) {
            message(activity.getString(R.string.places_none_here));
            return;
        }
        String coordinates = Place.coordinates(found.lat, found.lon);
        String note = found.mapCenterOnly
                ? activity.getString(R.string.places_center_warning) + "\n" + coordinates : coordinates;
        placeForm(R.string.places_save, note, found.name, null, null, (name, icon, list) -> {
            SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            iso.setTimeZone(TimeZone.getTimeZone("UTC"));
            Place existing = store.add(
                    new Place(name, found.lat, found.lon, found.link, iso.format(new Date()), icon, list));
            toast(existing == null ? activity.getString(R.string.places_saved)
                    : activity.getString(R.string.places_duplicate, existing.name));
            refreshMarkers();
        });
    }

    private interface PlaceResult {
        void accept(String name, String icon, String list) throws IOException;
    }

    private void placeForm(int title, String note, String name, String icon, String list, PlaceResult result) {
        LinearLayout form = form();
        if (note != null) form.addView(label(note));
        EditText nameInput = input(R.string.places_name_hint, name);
        form.addView(nameInput);

        form.addView(label(activity.getString(R.string.places_list)));
        Spinner spinner = new Spinner(activity);
        List<String> listNames = new ArrayList<>(); // position 0 of the spinner = no list
        fillLists(spinner, listNames, list);
        form.addView(spinner);
        Button newList = new Button(activity);
        newList.setText(R.string.places_new_list);
        newList.setOnClickListener(v -> listForm(null, created -> fillLists(spinner, listNames, created)));
        form.addView(newList);

        EditText iconInput = iconInput(form, icon, R.string.places_icon_of_place);

        dialog(title, form, () -> {
            int position = spinner.getSelectedItemPosition();
            result.accept(nameInput.getText().toString(), iconInput.getText().toString(),
                    position > 0 ? listNames.get(position - 1) : null);
        });
    }

    private void fillLists(Spinner spinner, List<String> names, String selected) {
        Library library = loadOrNull();
        if (library == null) return;
        sortLists(library.lists);
        names.clear();
        List<String> labels = new ArrayList<>();
        labels.add(activity.getString(R.string.places_no_list));
        for (PlaceList list : library.lists) {
            names.add(list.name);
            labels.add(withIcon(list.icon, list.name));
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(activity, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(names.indexOf(selected) + 1);
    }

    private interface Done {
        void accept(String listName) throws IOException;
    }

    private void listForm(PlaceList old, Done done) {
        LinearLayout form = form();
        EditText nameInput = input(R.string.places_name_hint, old == null ? "" : old.name);
        form.addView(nameInput);
        EditText iconInput = iconInput(form, old == null ? null : old.icon, R.string.places_icon_of_list);
        dialog(old == null ? R.string.places_new_list : R.string.places_edit_list, form, () -> {
            String name = nameInput.getText().toString().trim();
            if (store.saveList(old == null ? null : old.name, name, iconInput.getText().toString())) {
                refreshMarkers();
                done.accept(name);
            } else {
                message(activity.getString(R.string.places_list_name_taken));
            }
        });
    }

    // ---- showing saved places

    private void showOverview() {
        Library library = loadOrNull();
        if (library == null) return;
        sortLists(library.lists);
        sortPlaces(library.places);

        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        for (PlaceList list : library.lists) {
            int count = 0;
            for (Place place : library.places) if (list.name.equals(place.list)) count++;
            labels.add((list.icon != null ? list.icon : "📁") + " " + list.name + " (" + count + ")");
            actions.add(() -> showList(list.name));
        }
        for (Place place : library.places) {
            if (place.list != null) continue;
            labels.add(withIcon(place.icon, place.name));
            actions.add(() -> showActions(place, this::showOverview));
        }

        AlertDialog.Builder dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.places_title)
                .setPositiveButton(R.string.places_new_list, (d, w) -> listForm(null, name -> showOverview()))
                .setNeutralButton(R.string.places_more, (d, w) -> showMore())
                .setNegativeButton(R.string.places_close, null);
        // a message would hide the entries, so it is only set when there are none
        if (labels.isEmpty()) dialog.setMessage(R.string.places_empty);
        else dialog.setItems(labels.toArray(new CharSequence[0]), (d, which) -> actions.get(which).run());
        dialog.show();
    }

    private void showList(String name) {
        Library library = loadOrNull();
        if (library == null) return;
        PlaceList list = library.list(name);
        if (list == null) return;
        sortPlaces(library.places);
        List<Place> places = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (Place place : library.places) {
            if (!name.equals(place.list)) continue;
            places.add(place);
            labels.add(withIcon(place.icon, place.name));
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(activity)
                .setTitle(withIcon(list.icon, list.name))
                .setPositiveButton(R.string.places_edit_list, (d, w) -> listForm(list, this::showList))
                .setNeutralButton(R.string.places_delete_list, (d, w) -> confirm(
                        activity.getString(R.string.places_delete_list_confirm, name), () -> {
                            store.deleteList(name);
                            refreshMarkers();
                            showOverview();
                        }))
                .setNegativeButton(R.string.places_back, (d, w) -> showOverview());
        if (places.isEmpty()) dialog.setMessage(R.string.places_list_empty);
        else dialog.setItems(labels.toArray(new CharSequence[0]),
                (d, which) -> showActions(places.get(which), () -> showList(name)));
        dialog.show();
    }

    private void showActions(Place place, Runnable back) {
        CharSequence[] items = {activity.getString(R.string.places_open),
                activity.getString(R.string.places_edit), activity.getString(R.string.places_delete)};
        new AlertDialog.Builder(activity)
                .setTitle(withIcon(place.icon, place.name))
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        host.open(place.openUrl());
                    } else if (which == 1) {
                        placeForm(R.string.places_edit, null, place.name, place.icon, place.list, (name, icon, list) -> {
                            store.edit(place, name, icon, list);
                            refreshMarkers();
                            back.run();
                        });
                    } else {
                        confirm(activity.getString(R.string.places_delete_confirm, place.name), () -> {
                            store.delete(place);
                            refreshMarkers();
                            back.run();
                        });
                    }
                })
                .show();
    }

    private void showMore() {
        CharSequence[] items = {activity.getString(R.string.places_import),
                activity.getString(R.string.places_export), activity.getString(R.string.places_about)};
        new AlertDialog.Builder(activity)
                .setItems(items, (d, which) -> {
                    if (which == 0) pickFile(Intent.ACTION_OPEN_DOCUMENT, REQUEST_IMPORT);
                    else if (which == 1) pickFile(Intent.ACTION_CREATE_DOCUMENT, REQUEST_EXPORT);
                    else showAbout();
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

    // ---- import and export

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
                Library library = store.load();
                try (OutputStream out = activity.getContentResolver().openOutputStream(uri, "wt")) {
                    if (out == null) throw new IOException("No output");
                    out.write(Gpx.write(library).getBytes("UTF-8"));
                }
                toast(activity.getString(R.string.places_exported, library.places.size()));
            } else {
                Library incoming;
                try (InputStream in = activity.getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IOException("No input");
                    incoming = Gpx.read(in);
                }
                int added = store.addAll(incoming);
                refreshMarkers();
                message(activity.getString(R.string.places_imported, added, incoming.places.size() - added));
            }
        } catch (IOException | SecurityException e) {
            message(activity.getString(R.string.places_error));
        }
        return true;
    }

    // ---- small helpers

    private Library loadOrNull() {
        try {
            return store.load();
        } catch (IOException e) {
            message(activity.getString(R.string.places_error));
            return null;
        }
    }

    private static void sortLists(List<PlaceList> lists) {
        Collator collator = Collator.getInstance();
        Collections.sort(lists, (a, b) -> collator.compare(a.name, b.name));
    }

    private static void sortPlaces(List<Place> places) {
        Collator collator = Collator.getInstance();
        Collections.sort(places, (a, b) -> collator.compare(a.name, b.name));
    }

    private static String withIcon(String icon, String name) {
        return icon == null ? name : icon + " " + name;
    }

    private LinearLayout form() {
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        return form;
    }

    private TextView label(String text) {
        TextView view = new TextView(activity);
        view.setText(text);
        view.setPadding(0, dp(10), 0, 0);
        return view;
    }

    private EditText input(int hint, String text) {
        EditText input = new EditText(activity);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setHint(hint);
        input.setText(text);
        return input;
    }

    /** Text field for one emoji plus a row of common ones. */
    private EditText iconInput(LinearLayout form, String icon, int caption) {
        form.addView(label(activity.getString(caption)));
        EditText input = input(R.string.places_icon_hint, icon);
        form.addView(input);
        LinearLayout row = new LinearLayout(activity);
        row.addView(quickIcon("✖", v -> input.setText("")));
        for (String emoji : QUICK_ICONS) row.addView(quickIcon(emoji, v -> input.setText(emoji)));
        HorizontalScrollView scroll = new HorizontalScrollView(activity);
        scroll.addView(row);
        form.addView(scroll);
        return input;
    }

    private TextView quickIcon(String text, View.OnClickListener action) {
        TextView view = new TextView(activity);
        view.setText(text);
        view.setTextSize(24);
        view.setPadding(dp(8), dp(6), dp(8), dp(6));
        view.setOnClickListener(action);
        return view;
    }

    private interface Action {
        void run() throws IOException;
    }

    private void run(Action action) {
        try {
            action.run();
        } catch (IOException e) {
            message(activity.getString(R.string.places_error));
        }
    }

    private void dialog(int title, View content, Action ok) {
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(content);
        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> run(ok))
                .show();
    }

    private void confirm(String question, Action yes) {
        new AlertDialog.Builder(activity)
                .setMessage(question)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.places_delete, (d, w) -> run(yes))
                .show();
    }

    private void message(String text) {
        new AlertDialog.Builder(activity).setMessage(text).setPositiveButton(android.R.string.ok, null).show();
    }

    private void toast(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_LONG).show();
    }
}
