/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 */
package us.spotco.maps.places;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws the emojis of saved places above the map. This is a native view: the page of
 * Google Maps cannot see it and learns nothing about the saved places.
 */
final class MarkerOverlay extends View {

    private final PlacesUi.Host host;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Place> places = new ArrayList<>();
    private final List<String> icons = new ArrayList<>();
    private MapCamera camera;
    private boolean touching;
    private boolean moved;
    private float downX;
    private float downY;
    private long releasedAt;
    private String urlBeforeMove;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            postDelayed(this, 250);
        }
    };

    MarkerOverlay(Context context, PlacesUi.Host host) {
        super(context);
        this.host = host;
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(28 * getResources().getDisplayMetrics().density);
        paint.setColor(0xFF000000);
    }

    void show(Library library) {
        places.clear();
        icons.clear();
        for (Place place : library.places) {
            String icon = library.mapIcon(place);
            if (icon != null) {
                places.add(place);
                icons.add(icon);
            }
        }
        invalidate();
    }

    /** While the map is being dragged or zoomed the address is out of date, so the icons are hidden. */
    void onMapTouch(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            touching = true;
            downX = event.getX();
            downY = event.getY();
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            touching = false;
            releasedAt = SystemClock.uptimeMillis();
        } else if (!moved) {
            float slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
            if (event.getPointerCount() > 1 || Math.abs(event.getX() - downX) > slop || Math.abs(event.getY() - downY) > slop) {
                moved = true;
                urlBeforeMove = host.currentUrl();
                camera = null;
                invalidate();
            }
        }
    }

    private void refresh() {
        String url = host.currentUrl();
        if (moved) {
            long waited = SystemClock.uptimeMillis() - releasedAt;
            boolean unchanged = url != null && url.equals(urlBeforeMove);
            // wait for the new address; give up after 3 s (e.g. only a panel was scrolled)
            if (touching || waited < 500 || (unchanged && waited < 3000)) return;
            moved = false;
        }
        MapCamera next = MapCamera.parse(url);
        boolean same = next == null ? camera == null : camera != null
                && next.lat == camera.lat && next.lon == camera.lon && next.zoom == camera.zoom;
        if (!same) {
            camera = next;
            invalidate();
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        removeCallbacks(tick);
        if (visibility == VISIBLE) post(tick);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        View map = host.mapView();
        if (camera == null || map == null) return;
        int[] mapAt = new int[2];
        int[] ownAt = new int[2];
        map.getLocationInWindow(mapAt);
        getLocationInWindow(ownAt);
        float dp = getResources().getDisplayMetrics().density;
        float left = mapAt[0] - ownAt[0];
        float top = mapAt[1] - ownAt[1];
        float middleX = left + map.getWidth() / 2f;
        float middleY = top + map.getHeight() / 2f;
        canvas.save();
        // nothing outside the map and nothing over the search bar at the top
        canvas.clipRect(left, top + 64 * dp, left + map.getWidth(), top + map.getHeight());
        float baseline = -(paint.ascent() + paint.descent()) / 2;
        for (int i = 0; i < places.size(); i++) {
            double[] offset = camera.offset(places.get(i).lat, places.get(i).lon);
            double x = middleX + offset[0] * dp;
            double y = middleY + offset[1] * dp;
            if (Math.abs(offset[0]) * dp > map.getWidth() || Math.abs(offset[1]) * dp > map.getHeight()) continue;
            canvas.drawText(icons.get(i), (float) x, (float) y + baseline, paint);
        }
        canvas.restore();
    }
}
