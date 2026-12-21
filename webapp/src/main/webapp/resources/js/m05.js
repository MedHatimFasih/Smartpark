/* M5 - Réservation : position du navigateur, carte Leaflet, anti double clic. */

/** Remplit les champs cachés lat / lon du formulaire avec la position du navigateur. */
function smartparkLocate(formId, button) {
    var status = button.parentNode.querySelector('.locate-status') || document.querySelector('.locate-status');
    if (!navigator.geolocation) {
        status.textContent = 'Ce navigateur ne donne pas la position.';
        return;
    }
    status.textContent = 'Recherche de votre position…';
    navigator.geolocation.getCurrentPosition(function (pos) {
        document.getElementById(formId + ':lat').value = pos.coords.latitude.toFixed(6);
        document.getElementById(formId + ':lon').value = pos.coords.longitude.toFixed(6);
        status.textContent = 'Position trouvée.';
        smartparkShowMap(pos.coords.latitude, pos.coords.longitude);
    }, function () {
        status.textContent = 'Position refusée ou indisponible : autorisez-la dans le navigateur.';
    }, { enableHighAccuracy: true, timeout: 10000 });
}

var smartparkMapInstance = null;

/** Carte : position du conducteur, rayon et parkings trouvés (cercles : pas d'images à charger). */
function smartparkShowMap(lat, lon) {
    var el = document.getElementById('map');
    if (!el || !window.L) {
        return;
    }
    var hasPosition = !isNaN(lat) && !isNaN(lon);
    var center = hasPosition ? [lat, lon] : [31.6295, -8.0080]; // Marrakech par défaut
    if (!smartparkMapInstance) {
        smartparkMapInstance = L.map(el).setView(center, 14);
        L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
            maxZoom: 19,
            attribution: '&copy; contributeurs OpenStreetMap'
        }).addTo(smartparkMapInstance);
    } else {
        smartparkMapInstance.setView(center, 14);
    }
    if (hasPosition) {
        L.circleMarker(center, { radius: 8, color: '#1f3a5f', fillOpacity: 0.9 }).addTo(smartparkMapInstance).bindPopup('Vous êtes ici');
        var radius = parseInt(el.getAttribute('data-radius'), 10);
        if (radius) {
            L.circle(center, { radius: radius, color: '#0e7c86', fillOpacity: 0.05 }).addTo(smartparkMapInstance);
        }
    }
    var results = [];
    try { results = JSON.parse(el.getAttribute('data-results') || '[]'); } catch (e) { results = []; }
    results.forEach(function (p) {
        var popup = document.createElement('div');
        var name = document.createElement('strong');
        name.textContent = p.name;
        popup.appendChild(name);
        popup.appendChild(document.createElement('br'));
        popup.appendChild(document.createTextNode(p.free + ' place(s) libre(s)'));
        L.circleMarker([p.lat, p.lon], { radius: 9, color: p.free > 0 ? '#1b6b3a' : '#a3282b', fillOpacity: 0.8 })
            .addTo(smartparkMapInstance).bindPopup(popup);
    });
    if (!hasPosition && results.length) {
        smartparkMapInstance.fitBounds(results.map(function (p) { return [p.lat, p.lon]; }), { padding: [30, 30], maxZoom: 15 });
    }
}

document.addEventListener('DOMContentLoaded', function () {
    var el = document.getElementById('map');
    if (el) {
        smartparkShowMap(parseFloat(el.getAttribute('data-lat')), parseFloat(el.getAttribute('data-lon')));
    }
    // Anti double clic : un formulaire « once » n'est envoyé qu'une fois (la clé d'idempotence protège aussi côté serveur)
    document.querySelectorAll('form.once').forEach(function (form) {
        form.addEventListener('submit', function () {
            setTimeout(function () {
                form.querySelectorAll('input[type=submit]').forEach(function (b) { b.disabled = true; });
            }, 0);
        });
    });
});
