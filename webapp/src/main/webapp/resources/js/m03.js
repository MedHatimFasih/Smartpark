/* M3 - Plan des places en temps réel. Responsable : Idriss.
 * WebSocket de M4 : ws(s)://hôte/smartpark/ws/parkings/{parkingId}, messages {spotId, status, ts}.
 * Si le WebSocket est coupé, la page passe en rafraîchissement périodique (p:poll m03Poll). */
var M03 = (function () {
    'use strict';

    var STATUSES = ['LIBRE', 'RESERVEE', 'OCCUPEE', 'INDISPONIBLE'];
    var contextPath = '', socket = null, parkingId = null, labels = {}, retry = 0, retryTimer = null;

    function liveIndicator(state) {
        var el = document.getElementById('m03Live');
        if (el) { el.setAttribute('data-state', state); }
    }

    function poll(start) {
        if (typeof PF === 'undefined') { return; }
        var widget = PF('m03Poll');
        if (!widget) { return; }
        if (start && !widget.isActive()) { widget.start(); }
        if (!start && widget.isActive()) { widget.stop(); }
    }

    function close() {
        clearTimeout(retryTimer);
        if (socket) { socket.onclose = null; socket.close(); socket = null; }
    }

    function connect(id) {
        close();
        parkingId = id;
        if (parkingId == null || !('WebSocket' in window)) { liveIndicator('off'); poll(parkingId != null); return; }
        var scheme = window.location.protocol === 'https:' ? 'wss://' : 'ws://';
        socket = new WebSocket(scheme + window.location.host + contextPath + '/ws/parkings/' + encodeURIComponent(parkingId));
        socket.onopen = function () {
            retry = 0;
            liveIndicator('on');
            poll(false);
            // Rattrape les changements manqués pendant la coupure
            if (typeof window.m03Refresh === 'function') { window.m03Refresh(); }
        };
        socket.onmessage = function (event) {
            try { apply(JSON.parse(event.data)); } catch (e) { /* message ignoré */ }
        };
        socket.onclose = function () {
            liveIndicator('off');
            poll(true);
            retry = Math.min(retry + 1, 6);
            retryTimer = setTimeout(function () { connect(parkingId); }, 1000 * Math.pow(2, retry));
        };
    }

    function apply(event) {
        if (!event || event.spotId == null || STATUSES.indexOf(event.status) < 0) { return; }
        var tile = document.querySelector('.m03-spot[data-spot-id="' + event.spotId + '"]');
        if (!tile) { return; }
        var old = STATUSES.filter(function (s) { return tile.classList.contains('is-' + s); })[0];
        if (old === event.status) { return; }
        if (old) { tile.classList.remove('is-' + old); }
        tile.classList.add('is-' + event.status, 'is-flash');
        setTimeout(function () { tile.classList.remove('is-flash'); }, 1600);
        var label = tile.querySelector('[data-status-label]');
        if (label && labels[event.status]) { label.textContent = labels[event.status]; }
        if (tile.title && old && labels[old] && labels[event.status]) {
            tile.title = tile.title.replace(labels[old], labels[event.status]);
        }
        counter(old, -1);
        counter(event.status, +1);
    }

    function counter(status, delta) {
        if (!status) { return; }
        var el = document.querySelector('[data-count="' + status + '"]');
        if (el) { el.textContent = Math.max(0, (parseInt(el.textContent, 10) || 0) + delta); }
    }

    function init(path, id, statusLabels) {
        contextPath = path || '';
        labels = statusLabels || {};
        connect(id);
        window.addEventListener('beforeunload', close);
    }

    return { init: init, connect: connect, apply: apply };
})();
