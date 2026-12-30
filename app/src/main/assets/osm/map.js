/*
 * Ultimate Maps - Copyright (c) 2026 FelixxlPluto
 * Licensed under the GNU Affero General Public License, version 3 or later. See LICENSE.
 *
 * The OpenStreetMap view. The app calls the functions in "um"; the page reports
 * events back as um:// addresses, which the app intercepts.
 */
var um = (function () {
  var OSM = '<a href="https://www.openstreetmap.org/copyright">© OpenStreetMap</a>';
  var map = L.map('map', { zoomControl: false, zoomSnap: 0.25, worldCopyJump: true, tapHold: true }).setView([51.2, 10.4], 6);
  map.attributionControl.setPrefix(false);
  L.control.scale({ imperial: false }).addTo(map);

  function tiles(url, attribution, maxNative) {
    return L.tileLayer(url, {
      attribution: attribution, maxZoom: 20, maxNativeZoom: maxNative,
      referrerPolicy: 'strict-origin-when-cross-origin' // the tile servers require a referrer
    });
  }
  var layers = {
    standard: [tiles('https://tile.openstreetmap.org/{z}/{x}/{y}.png', OSM, 19)],
    cycle: [tiles('https://{s}.tile-cyclosm.openstreetmap.fr/cyclosm/{z}/{x}/{y}.png', OSM + ', CyclOSM', 19)],
    hiking: [tiles('https://tile.openstreetmap.org/{z}/{x}/{y}.png', OSM, 19),
             tiles('https://tile.waymarkedtrails.org/hiking/{z}/{x}/{y}.png', 'Waymarked Trails', 18)]
  };
  var shown = [];
  var saved = L.layerGroup().addTo(map);
  var pin = null;
  var me = L.layerGroup().addTo(map);

  function send(message) { window.location.href = 'um://' + message; }

  function emoji(lat, lon, text) {
    var box = document.createElement('div');
    box.textContent = text;
    return L.marker([lat, lon], { icon: L.divIcon({ className: 'um', html: box, iconSize: [36, 36], iconAnchor: [18, 18] }) });
  }

  map.on('contextmenu', function (e) {
    var p = e.latlng.wrap();
    send('hold/' + p.lat.toFixed(7) + '/' + p.lng.toFixed(7));
  });
  map.on('locationfound', function (e) {
    me.clearLayers();
    L.circle(e.latlng, { radius: e.accuracy, weight: 1, interactive: false }).addTo(me);
    L.circleMarker(e.latlng, { radius: 7, color: '#fff', weight: 2, fillColor: '#1a73e8', fillOpacity: 1, interactive: false }).addTo(me);
  });
  map.on('locationerror', function () { send('nolocation'); });

  return {
    layer: function (name) {
      shown.forEach(function (l) { map.removeLayer(l); });
      shown = layers[name] || layers.standard;
      shown.forEach(function (l) { l.addTo(map); });
    },
    show: function (lat, lon, zoom) { map.setView([lat, lon], zoom, { animate: false }); },
    view: function () {
      var c = map.getCenter().wrap();
      return [c.lat, c.lng, map.getZoom()];
    },
    // [[lat, lon, emoji], ...]; a tap reports the position in this array
    markers: function (list) {
      saved.clearLayers();
      list.forEach(function (m, i) {
        emoji(m[0], m[1], m[2]).on('click', function () { send('marker/' + i); }).addTo(saved);
      });
    },
    pin: function (lat, lon) {
      um.unpin();
      pin = emoji(lat, lon, '📍').on('click', function () { send('pin'); }).addTo(map);
    },
    unpin: function () { if (pin) { map.removeLayer(pin); pin = null; } },
    locate: function () { map.locate({ setView: true, maxZoom: 17, enableHighAccuracy: true, timeout: 15000 }); }
  };
})();
um.layer('standard');
