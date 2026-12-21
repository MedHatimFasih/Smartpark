/* M2 - Gestion des parkings : cartes Leaflet (vue d'ensemble, choix de la position, fiche d'un parking).
 * Responsable : Idriss. Données : JSON [{id, name, address, lat, lng, free, capacity, active}] fourni par le bean. */
var M02 = (function () {
    'use strict';

    var DEFAULT_CENTER = [33.5731, -7.5898]; // Casablanca
    var TILES = 'https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png';
    var ATTRIBUTION = '&copy; OpenStreetMap';
    var overview = null, overviewLayer = null, picker = null, pickerMarker = null;

    function tiles(map) {
        L.tileLayer(TILES, { maxZoom: 19, attribution: ATTRIBUTION }).addTo(map);
    }

    function escapeHtml(text) {
        return String(text == null ? '' : text).replace(/[&<>"']/g, function (c) {
            return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
        });
    }

    function readPoints(element) {
        if (!element) { return []; }
        try { return JSON.parse(element.getAttribute('data-points') || '[]') || []; } catch (e) { return []; }
    }

    function colorFor(point) {
        if (!point.active) { return '#5f6b78'; }
        if (!point.capacity) { return '#5f6b78'; }
        var ratio = point.free / point.capacity;
        return ratio <= 0.1 ? '#b3261e' : (ratio <= 0.3 ? '#b26a00' : '#1b8a4b');
    }

    /* ---------- Vue d'ensemble de la console ---------- */
    function initOverview() {
        var element = document.getElementById('m02Map');
        if (!element || typeof L === 'undefined') { return; }
        overview = L.map(element, { scrollWheelZoom: false }).setView(DEFAULT_CENTER, 12);
        tiles(overview);
        overviewLayer = L.layerGroup().addTo(overview);
        drawOverview();
    }

    function drawOverview() {
        if (!overview) { return; }
        var element = document.getElementById('m02Map');
        var points = readPoints(document.getElementById('mapData'));
        var detailUrl = element.getAttribute('data-detail-url');
        overviewLayer.clearLayers();
        var bounds = [];
        points.forEach(function (p) {
            if (p.lat == null || p.lng == null) { return; }
            var marker = L.circleMarker([p.lat, p.lng], {
                radius: 10, weight: 2, color: '#fff', fillColor: colorFor(p), fillOpacity: 0.95
            });
            marker.bindPopup('<strong>' + escapeHtml(p.name) + '</strong><br/>' + escapeHtml(p.address)
                + '<br/>' + escapeHtml(p.free) + ' / ' + escapeHtml(p.capacity) + ' places libres'
                + '<br/><a href="' + detailUrl + encodeURIComponent(p.id) + '">Voir le parking</a>');
            marker.addTo(overviewLayer);
            bounds.push([p.lat, p.lng]);
        });
        if (bounds.length === 1) { overview.setView(bounds[0], 15); }
        else if (bounds.length > 1) { overview.fitBounds(bounds, { padding: [30, 30] }); }
    }

    function refreshMap() {
        if (typeof window.m02ReloadPoints === 'function') { window.m02ReloadPoints(); }
    }

    /* ---------- Choix de la position dans le formulaire ---------- */
    function field(cls) { return document.querySelector('#parkingDialogForm input.' + cls); }

    function initPicker() {
        var element = document.getElementById('m02Picker');
        if (!element || typeof L === 'undefined') { return; }
        var lat = field('m02-lat'), lng = field('m02-lng');
        if (picker) { picker.remove(); picker = null; pickerMarker = null; }
        var start = (lat && lat.value && lng && lng.value)
            ? [parseFloat(lat.value.replace(',', '.')), parseFloat(lng.value.replace(',', '.'))] : null;
        picker = L.map(element).setView(start || DEFAULT_CENTER, start ? 16 : 12);
        tiles(picker);
        if (start) { place(start); }
        picker.on('click', function (event) {
            place([event.latlng.lat, event.latlng.lng]);
            write(event.latlng.lat, event.latlng.lng);
        });
        [lat, lng].forEach(function (input) {
            if (!input) { return; }
            input.addEventListener('change', function () {
                var a = parseFloat(lat.value.replace(',', '.')), b = parseFloat(lng.value.replace(',', '.'));
                if (!isNaN(a) && !isNaN(b) && Math.abs(a) <= 90 && Math.abs(b) <= 180) {
                    place([a, b]); picker.setView([a, b], 16);
                }
            });
        });
        // Le dialogue vient de s'ouvrir : la carte doit recalculer sa taille
        setTimeout(function () { if (picker) { picker.invalidateSize(); } }, 200);
    }

    function place(latlng) {
        if (pickerMarker) { pickerMarker.setLatLng(latlng); return; }
        pickerMarker = L.marker(latlng, { draggable: true }).addTo(picker);
        pickerMarker.on('dragend', function () {
            var p = pickerMarker.getLatLng();
            write(p.lat, p.lng);
        });
    }

    function write(a, b) {
        var lat = field('m02-lat'), lng = field('m02-lng');
        if (lat) { lat.value = a.toFixed(6); }
        if (lng) { lng.value = b.toFixed(6); }
    }

    /* ---------- Carte de la fiche d'un parking ---------- */
    function initDetail(elementId) {
        var element = document.getElementById(elementId);
        if (!element || typeof L === 'undefined') { return; }
        var lat = parseFloat(element.getAttribute('data-lat')), lng = parseFloat(element.getAttribute('data-lng'));
        if (isNaN(lat) || isNaN(lng)) { return; }
        var map = L.map(element, { scrollWheelZoom: false }).setView([lat, lng], 16);
        tiles(map);
        L.marker([lat, lng]).addTo(map).bindPopup(escapeHtml(element.getAttribute('data-name')));
    }

    return { initOverview: initOverview, drawOverview: drawOverview, refreshMap: refreshMap,
             initPicker: initPicker, initDetail: initDetail };
})();
