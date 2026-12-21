/* M9 (partie gestionnaire) - Alertes en direct : signal sonore et notification du navigateur quand le nombre
 * d'alertes non lues augmente après un rafraîchissement. Responsable : Idriss. */
var M09M = (function () {
    'use strict';

    var lastUnread = null, texts = {};

    function unread() {
        var el = document.querySelector('[data-m09m-unread]');
        return el ? parseInt(el.getAttribute('data-m09m-unread'), 10) || 0 : 0;
    }

    function beep() {
        try {
            var Ctx = window.AudioContext || window.webkitAudioContext;
            if (!Ctx) { return; }
            var ctx = new Ctx(), osc = ctx.createOscillator(), gain = ctx.createGain();
            osc.type = 'sine'; osc.frequency.value = 880;
            gain.gain.setValueAtTime(0.08, ctx.currentTime);
            gain.gain.exponentialRampToValueAtTime(0.0001, ctx.currentTime + 0.35);
            osc.connect(gain); gain.connect(ctx.destination);
            osc.start(); osc.stop(ctx.currentTime + 0.35);
        } catch (e) { /* son indisponible */ }
    }

    function browserNotify(count) {
        if (!('Notification' in window) || Notification.permission !== 'granted' || !document.hidden) { return; }
        new Notification(texts.title || 'SmartPark', { body: (texts.body || '').replace('{0}', count), tag: 'smartpark-alerts' });
    }

    function checkNew() {
        var now = unread();
        if (lastUnread !== null && now > lastUnread) {
            beep();
            browserNotify(now - lastUnread);
            document.querySelectorAll('.m09m-alert.is-unread').forEach(function (el, index) {
                if (index < now - lastUnread) { el.classList.add('is-new'); }
            });
        }
        lastUnread = now;
    }

    function askPermission(button) {
        if (!('Notification' in window)) { button.disabled = true; return; }
        Notification.requestPermission().then(function (result) {
            button.querySelector('.ui-button-text').textContent = result === 'granted' ? texts.granted : texts.denied;
            button.disabled = true;
        });
    }

    function init(options) {
        texts = options || {};
        lastUnread = unread();
        var button = document.querySelector('.m09m-browser-btn');
        if (button && 'Notification' in window && Notification.permission !== 'default') {
            button.querySelector('.ui-button-text').textContent =
                Notification.permission === 'granted' ? texts.granted : texts.denied;
            button.disabled = true;
        }
    }

    /** WebSocket : à chaque signal, la page recharge son fil ; reconnexion automatique, délai croissant. */
    function connect(contextPath, retry) {
        if (!('WebSocket' in window)) { return; }
        var attempt = retry || 0;
        var scheme = window.location.protocol === 'https:' ? 'wss://' : 'ws://';
        var socket = new WebSocket(scheme + window.location.host + contextPath + '/ws/manager/alerts');
        socket.onopen = function () {
            if (attempt > 0 && window.m09mRefresh) { window.m09mRefresh(); }
            attempt = 0;
        };
        socket.onmessage = function () { if (window.m09mRefresh) { window.m09mRefresh(); } };
        socket.onclose = function () {
            attempt = Math.min(attempt + 1, 6);
            setTimeout(function () { connect(contextPath, attempt); }, 1000 * Math.pow(2, attempt));
        };
    }

    return { init: init, connect: connect, checkNew: checkNew, askPermission: askPermission };
})();
