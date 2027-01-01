/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 */
package us.spotco.maps.places;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.GeolocationPermissions;
import android.webkit.WebView;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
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

/** Buttons and dialogs for saved places and lists. */
public final class PlacesUi {

    /** What this needs from the map. */
    public interface Host {
        String currentUrl();

        void open(String url);

        /** The Google Maps view. */
        WebView mapView();
    }

    private static final int REQUEST_EXPORT = 4101;
    private static final int REQUEST_IMPORT = 4102;
    private static final String SOURCE_URL = "https://github.com/FelixxlPluto/maps";
    private static final String[] QUICK_ICONS = {"⭐", "❤️", "🍕", "☕", "🍺", "🏠", "🏖️", "🥾", "🛒", "📷"};

    private final Activity activity;
    private final Host host;
    private final PlaceStore store;
    private final MapSwitcher maps;

    public PlacesUi(Activity activity, Host host) {
        this.activity = activity;
        this.host = host;
        // "no backup" directory: the list never goes into a cloud backup
        this.store = new PlaceStore(activity.getNoBackupFilesDir());
        this.maps = new MapSwitcher(activity, host, this);
    }

    public void addButtons() {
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
        maps.addButtons();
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

    // ---- saving and editing a place

    public static boolean hasOwnMap(Context context) {
        return MapDownloads.best(context) != null;
    }

    public void showOwnMap() {
        maps.showOsm();
    }

    public void askGoogleLocation(String origin, GeolocationPermissions.Callback callback) {
        maps.askGoogleLocation(origin, callback);
    }

    /** @return true if the back key was used to go back to Google. */
    public boolean onBack() {
        if (!maps.isOsm() || !maps.cameFromGoogle()) return false;
        maps.backToGoogle();
        return true;
    }

    public void onGooglePageFinished(WebView view, String url) {
        maps.onGooglePageFinished(view, url);
    }

    /** Saves a position picked on the OSM map. */
    void saveSpot(MapSwitcher.Spot spot) {
        String coordinates = Place.coordinates(spot.lat, spot.lon);
        String note = spot.mapCenter
                ? activity.getString(R.string.osm_center_note) + "\n" + coordinates : coordinates;
        save(note, spot.name, spot.lat, spot.lon, null);
    }

    private void save(String note, String fallback, double lat, double lon, String link) {
        placeForm(R.string.places_save, note, "", fallback, null, null, (name, icon, list) -> {
            SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            iso.setTimeZone(TimeZone.getTimeZone("UTC"));
            Place existing = store.add(new Place(name, lat, lon, link, iso.format(new Date()), icon, list));
            toast(existing == null ? activity.getString(R.string.places_saved)
                    : activity.getString(R.string.places_duplicate, existing.name));
            maps.removePin();
            maps.refresh();
        });
    }

    private void savePlace() {
        if (maps.isOsm()) {
            maps.currentSpot(this::saveSpot);
            return;
        }
        PlaceUrlParser.Result found = PlaceUrlParser.parse(host.currentUrl());
        if (found == null) {
            message(activity.getString(R.string.places_none_here));
            return;
        }
        String coordinates = Place.coordinates(found.lat, found.lon);
        String note = found.mapCenterOnly
                ? activity.getString(R.string.places_center_warning) + "\n" + coordinates : coordinates;
        save(note, found.name, found.lat, found.lon, found.link);
    }

    private interface PlaceResult {
        void accept(String name, String icon, String list) throws IOException;
    }

    private void placeForm(int title, String note, String name, String fallback, String icon, String list,
                           PlaceResult result) {
        LinearLayout form = form();
        if (note != null) form.addView(label(note));
        EditText nameInput = input(R.string.places_name_hint, name);
        if (!fallback.isEmpty()) nameInput.setHint(fallback);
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

        // a place has either a list or its own icon: the icon fields are only there without a list
        LinearLayout iconArea = new LinearLayout(activity);
        iconArea.setOrientation(LinearLayout.VERTICAL);
        EditText iconInput = iconInput(iconArea, icon);
        form.addView(iconArea);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                iconArea.setVisibility(position == 0 ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        dialog(title, form, () -> {
            int position = spinner.getSelectedItemPosition();
            String typed = nameInput.getText().toString().trim();
            result.accept(typed.isEmpty() ? fallback : typed, iconInput.getText().toString(),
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
        EditText iconInput = iconInput(form, old == null ? null : old.icon);
        dialog(old == null ? R.string.places_new_list : R.string.places_edit_list, form, () -> {
            String name = nameInput.getText().toString().trim();
            if (store.saveList(old == null ? null : old.name, name, iconInput.getText().toString())) {
                maps.refresh();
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

        List<Row> rows = new ArrayList<>();
        if (!library.lists.isEmpty()) rows.add(Row.header(activity.getString(R.string.places_lists)));
        for (PlaceList list : library.lists) {
            int count = 0;
            for (Place place : library.places) if (list.name.equals(place.list)) count++;
            rows.add(new Row((list.icon != null ? list.icon : "📁") + "  " + list.name, count + "  ›",
                    () -> showList(list.name), () -> showListMenu(list)));
        }
        List<Row> single = new ArrayList<>();
        for (Place place : library.places) {
            if (place.list == null) single.add(placeRow(place, this::showOverview));
        }
        if (!single.isEmpty()) rows.add(Row.header(activity.getString(R.string.places_single)));
        rows.addAll(single);

        showRows(new AlertDialog.Builder(activity)
                .setTitle(R.string.places_title)
                .setPositiveButton(R.string.places_new_list, (d, w) -> listForm(null, name -> showOverview()))
                .setNeutralButton(R.string.places_more, (d, w) -> showMore())
                .setNegativeButton(R.string.places_close, null), rows, R.string.places_empty);
    }

    private void showList(String name) {
        Library library = loadOrNull();
        if (library == null) return;
        PlaceList list = library.list(name);
        if (list == null) return;
        sortPlaces(library.places);
        List<Row> rows = new ArrayList<>();
        for (Place place : library.places) {
            if (name.equals(place.list)) rows.add(placeRow(place, () -> showList(name)));
        }
        showRows(new AlertDialog.Builder(activity)
                .setTitle(withIcon(list.icon, list.name))
                .setNegativeButton(R.string.places_back, (d, w) -> showOverview()), rows, R.string.places_list_empty);
    }

    /** Tap: go there. Hold: edit or delete. */
    private Row placeRow(Place place, Runnable back) {
        return new Row(withIcon(place.icon, place.name), null,
                () -> {
            if (maps.isOsm()) maps.goTo(place);
            else host.open(place.openUrl());
        }, () -> showPlaceMenu(place, back));
    }

    private void showPlaceMenu(Place place, Runnable back) {
        showMenu(withIcon(place.icon, place.name), R.string.places_edit, () -> editPlace(place, back),
                R.string.places_delete, () -> deletePlace(place, back));
    }

    private void editPlace(Place place, Runnable back) {
        placeForm(R.string.places_edit, null, place.name, place.name, place.icon, place.list, (name, icon, list) -> {
            store.edit(place, name, icon, list);
            maps.refresh();
            back.run();
        });
    }

    private void deletePlace(Place place, Runnable back) {
        confirm(activity.getString(R.string.places_delete_confirm, place.name), () -> {
            store.delete(place);
            maps.refresh();
            back.run();
        });
    }

    /** Tap on an emoji in the OSM map. */
    void showMarkerMenu(Place place) {
        CharSequence[] items = {activity.getString(R.string.places_show_google),
                activity.getString(R.string.places_navigate), activity.getString(R.string.places_edit),
                activity.getString(R.string.places_delete)};
        new AlertDialog.Builder(activity)
                .setTitle(place.name)
                .setItems(items, (d, which) -> {
                    if (which == 0) maps.showGoogle(place.openUrl());
                    else if (which == 1) maps.navigate(place);
                    else if (which == 2) editPlace(place, () -> { });
                    else deletePlace(place, () -> { });
                })
                .show();
    }

    private void showListMenu(PlaceList list) {
        showMenu(withIcon(list.icon, list.name), R.string.places_edit_list,
                () -> listForm(list, name -> showOverview()),
                R.string.places_delete_list, () -> confirm(
                        activity.getString(R.string.places_delete_list_confirm, list.name), () -> {
                            store.deleteList(list.name);
                            maps.refresh();
                            showOverview();
                        }));
    }

    private void showMenu(String title, int first, Runnable onFirst, int second, Runnable onSecond) {
        CharSequence[] items = {activity.getString(first), activity.getString(second)};
        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setItems(items, (d, which) -> (which == 0 ? onFirst : onSecond).run())
                .show();
    }

    /** One line of the overview: a section title, a list or a place. */
    private static final class Row {
        final String text;
        final String end;
        final Runnable tap;
        final Runnable hold;

        Row(String text, String end, Runnable tap, Runnable hold) {
            this.text = text;
            this.end = end;
            this.tap = tap;
            this.hold = hold;
        }

        static Row header(String text) {
            return new Row(text, null, null, null);
        }
    }

    private void showRows(AlertDialog.Builder builder, List<Row> rows, int emptyText) {
        if (rows.isEmpty()) {
            builder.setMessage(emptyText).show();
            return;
        }
        ListView view = new ListView(activity);
        view.setAdapter(new BaseAdapter() {
            @Override
            public int getCount() {
                return rows.size();
            }

            @Override
            public Object getItem(int position) {
                return rows.get(position);
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public boolean areAllItemsEnabled() {
                return false;
            }

            @Override
            public boolean isEnabled(int position) {
                return rows.get(position).tap != null;
            }

            @Override
            public View getView(int position, View reused, ViewGroup parent) {
                return rowView(rows.get(position));
            }
        });
        AlertDialog dialog = builder.setView(view).show();
        view.setOnItemClickListener((parent, v, position, id) -> {
            dialog.dismiss();
            rows.get(position).tap.run();
        });
        view.setOnItemLongClickListener((parent, v, position, id) -> {
            if (rows.get(position).hold == null) return false;
            dialog.dismiss();
            rows.get(position).hold.run();
            return true;
        });
    }

    /** Lists look different from places: bold, shaded, with the number of places and an arrow. */
    private View rowView(Row row) {
        boolean header = row.tap == null;
        boolean isList = row.end != null;
        LinearLayout line = new LinearLayout(activity);
        line.setPadding(dp(24), dp(header ? 14 : 13), dp(24), dp(header ? 4 : 13));
        if (isList) line.setBackgroundColor(0x22808080);
        TextView text = new TextView(activity);
        text.setText(row.text);
        text.setTextSize(header ? 13 : 17);
        if (header) text.setAlpha(0.6f);
        if (isList) text.setTypeface(Typeface.DEFAULT_BOLD);
        line.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (isList) {
            TextView end = new TextView(activity);
            end.setText(row.end);
            end.setTextSize(17);
            line.addView(end);
        }
        return line;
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
                maps.refresh();
                    message(activity.getString(R.string.places_imported, added, incoming.places.size() - added));
            }
        } catch (IOException | SecurityException e) {
            message(activity.getString(R.string.places_error));
        }
        return true;
    }

    // ---- small helpers

    Library loadOrNull() {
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

    /** Text field for any emoji of the keyboard, plus a row of common ones. */
    private EditText iconInput(LinearLayout form, String icon) {
        EditText input = input(R.string.places_icon_hint, icon);
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                // the newest emoji wins, so nothing has to be deleted first
                String typed = Place.firstEmoji(text.subSequence(start, start + count).toString());
                if (typed != null && !typed.contentEquals(text)) {
                    input.setText(typed);
                    input.setSelection(input.length());
                }
            }

            @Override
            public void afterTextChanged(Editable text) {
            }
        });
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
