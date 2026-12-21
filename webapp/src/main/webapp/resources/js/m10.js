/* M10 - Occupation en direct : écoute le WebSocket de M4 (un canal par parking) et demande les nouveaux chiffres au serveur. */
// shortcut: une connexion par parking visible ; prévoir un canal global si un compte suit des dizaines de parkings
document.addEventListener('DOMContentLoaded', function () {
    'use strict';
    var root = document.getElementById('m10Live');
    if (!root) { return; }
    var ids = root.getAttribute('data-parkings').split(',').filter(Boolean);
    var open = 0;
    var timer = null;

    function show() {
        document.getElementById('live').textContent = ids.length > 0 && open === ids.length
            ? 'Occupation en direct' : 'Mise à jour toutes les 60 secondes';
    }

    /** Une entrée change la place deux fois de suite : un seul rafraîchissement pour les deux. */
    function refresh() {
        clearTimeout(timer);
        timer = setTimeout(function () { window.m10Refresh(); }, 400);
    }

    function connect(id, delay) {
        var opened = false;
        var socket = new WebSocket((location.protocol === 'https:' ? 'wss://' : 'ws://') + location.host
            + root.getAttribute('data-context') + '/ws/parkings/' + id);
        socket.onopen = function () {
            opened = true;
            open++;
            show();
            if (delay > 0) { refresh(); } // rattrape les changements manqués pendant la coupure
        };
        socket.onmessage = function (event) {
            try { if (JSON.parse(event.data).status) { refresh(); } } catch (e) { /* message ignoré */ }
        };
        socket.onclose = function () {
            if (opened) { open--; }
            show();
            var next = opened || !delay ? 2000 : Math.min(delay * 2, 60000);
            setTimeout(function () { connect(id, next); }, next);
        };
    }

    show();
    ids.forEach(function (id) { connect(id, 0); });
});
