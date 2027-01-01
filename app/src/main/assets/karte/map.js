/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 *
 * "Meine Karte": an offline vector map (PMTiles file on the phone), or online
 * OpenStreetMap layers when chosen. The app calls the functions in "um"; the page
 * reports events back as um:// addresses, which the app intercepts.
 */
var um = (function () {
  var BASE = 'https://felixxlpluto.github.io/';
  var dark = window.matchMedia('(prefers-color-scheme: dark)').matches;
  var OSM = '<a href="https://www.openstreetmap.org/copyright">© OpenStreetMap</a>';
  var protocol = new pmtiles.Protocol();
  maplibregl.addProtocol('pmtiles', protocol.tile);

  // the app answers these requests from the map file, no network involved
  function addFile(region) {
    protocol.add(new pmtiles.PMTiles({
      getKey: function () { return region; },
      getBytes: function (offset, length) {
        return fetch(BASE + 'pm/' + region + '?o=' + offset + '&l=' + length)
          .then(function (r) { return r.arrayBuffer(); })
          .then(function (data) { return { data: data }; });
      }
    }));
  }

  function empty() {
    return { version: 8, sources: {}, layers: [{ id: 'bg', type: 'background', paint: { 'background-color': dark ? '#222' : '#e8e8e8' } }] };
  }
  function raster(list) {
    var style = { version: 8, sources: {}, layers: [] };
    list.forEach(function (entry, i) {
      style.sources['r' + i] = { type: 'raster', tiles: entry[0], tileSize: 256, maxzoom: entry[2], attribution: entry[1] };
      style.layers.push({ id: 'r' + i, type: 'raster', source: 'r' + i });
    });
    return style;
  }
  var ONLINE = {
    standard: [[['https://tile.openstreetmap.org/{z}/{x}/{y}.png'], OSM, 19]],
    cycle: [[['a', 'b', 'c'].map(function (s) { return 'https://' + s + '.tile-cyclosm.openstreetmap.fr/cyclosm/{z}/{x}/{y}.png'; }), OSM + ', CyclOSM', 19]],
    hiking: [[['https://tile.openstreetmap.org/{z}/{x}/{y}.png'], OSM, 19],
             [['https://tile.waymarkedtrails.org/hiking/{z}/{x}/{y}.png'], 'Waymarked Trails', 18]]
  };

  var map = new maplibregl.Map({
    container: 'map', style: empty(), center: [6.96, 50.94], zoom: 10, maxZoom: 20,
    attributionControl: false, dragRotate: false, pitchWithRotate: false, touchPitch: false, fadeDuration: 0
  });
  map.touchZoomRotate.disableRotation();
  map.addControl(new maplibregl.AttributionControl({ compact: true }), 'bottom-right');
  map.addControl(new maplibregl.ScaleControl(), 'bottom-left');
  var saved = [];
  var pin = null;
  var me = null;

  function send(message) { window.location.href = 'um://' + message; }

  function emoji(lat, lon, text, message) {
    var box = document.createElement('div');
    box.className = 'um';
    box.textContent = text;
    box.addEventListener('click', function (e) { e.stopPropagation(); send(message); });
    return new maplibregl.Marker({ element: box }).setLngLat([lon, lat]).addTo(map);
  }

  // long press: some browsers report it as "contextmenu", otherwise the timer does
  var timer = null, start = null, last = 0;
  function hold(at) {
    if (Date.now() - last < 1000) return;
    last = Date.now();
    var p = at.wrap();
    send('hold/' + p.lat.toFixed(7) + '/' + p.lng.toFixed(7));
  }
  function cancel() { clearTimeout(timer); }
  map.on('touchstart', function (e) {
    cancel();
    if (e.points.length !== 1) return;
    start = e.point;
    timer = setTimeout(function () { hold(e.lngLat); }, 600);
  });
  map.on('touchmove', function (e) { if (start && e.point.dist(start) > 8) cancel(); });
  ['touchend', 'touchcancel', 'movestart'].forEach(function (name) { map.on(name, cancel); });
  map.on('contextmenu', function (e) { hold(e.lngLat); });

  // zoom levels outside this page count like Google's: one higher than MapLibre's
  function view() {
    var c = map.getCenter().wrap();
    return [c.lat, c.lng, map.getZoom() + 1];
  }
  map.on('moveend', function () { send('moved/' + view().join('/')); });

  return {
    offline: function (region) {
      addFile(region);
      map.setStyle({
        version: 8,
        glyphs: BASE + 'fonts/{fontstack}/{range}.pbf',
        sprite: BASE + 'sprites/' + (dark ? 'dark' : 'light'),
        sources: { protomaps: { type: 'vector', url: 'pmtiles://' + region, attribution: OSM + ', Protomaps' } },
        layers: dark ? LAYERS_DARK : LAYERS_LIGHT
      }, { diff: false });
    },
    online: function (name) { map.setStyle(raster(ONLINE[name] || ONLINE.standard), { diff: false }); },
    show: function (lat, lon, zoom) { map.jumpTo({ center: [lon, lat], zoom: zoom - 1 }); },
    view: view,
    // [[lat, lon, emoji], ...]; a tap reports the position in this array
    markers: function (list) {
      saved.forEach(function (m) { m.remove(); });
      saved = list.map(function (m, i) { return emoji(m[0], m[1], m[2], 'marker/' + i); });
    },
    pin: function (lat, lon) { um.unpin(); pin = emoji(lat, lon, '📍', 'pin'); },
    unpin: function () { if (pin) { pin.remove(); pin = null; } },
    locate: function () {
      navigator.geolocation.getCurrentPosition(function (p) {
        var at = [p.coords.longitude, p.coords.latitude];
        if (me) me.remove();
        var dot = document.createElement('div');
        dot.className = 'me';
        me = new maplibregl.Marker({ element: dot }).setLngLat(at).addTo(map);
        map.easeTo({ center: at, zoom: Math.max(map.getZoom(), 15) });
      }, function () { send('nolocation'); }, { enableHighAccuracy: true, timeout: 15000 });
    }
  };
})();
