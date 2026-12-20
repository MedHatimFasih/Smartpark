/* M9 - Notifications du conducteur : cloche en direct et notifications du navigateur. */

/** Appelé par f:websocket quand une notification arrive pour le conducteur connecté. */
function smartparkNotification(message) {
    var badge = document.getElementById('bell-count');
    if (badge) {
        var count = (parseInt(badge.getAttribute('data-count'), 10) || 0) + 1;
        badge.setAttribute('data-count', count);
        badge.textContent = count;
    }
    var box = document.getElementById('notification-toasts');
    if (box) {
        // textContent : le texte de la notification n'est jamais interprété comme du HTML
        var toast = document.createElement('div');
        toast.className = 'toast';
        var title = document.createElement('strong');
        title.textContent = message.title;
        var body = document.createElement('span');
        body.textContent = message.message;
        toast.appendChild(title);
        toast.appendChild(body);
        box.appendChild(toast);
        setTimeout(function () { toast.remove(); }, 8000);
    }
    if ('Notification' in window && Notification.permission === 'granted' && document.hidden) {
        new Notification(message.title, { body: message.message });
    }
}

/** Bouton du centre de notifications : demande l'autorisation au navigateur. */
function smartparkAskBrowserPermission(button) {
    if (!('Notification' in window)) {
        button.textContent = 'Ce navigateur ne gère pas les notifications';
        button.disabled = true;
        return;
    }
    Notification.requestPermission().then(function (choice) {
        button.textContent = choice === 'granted'
            ? 'Notifications du navigateur activées'
            : 'Notifications du navigateur refusées (réglage du navigateur)';
        button.disabled = choice === 'granted';
    });
}

document.addEventListener('DOMContentLoaded', function () {
    var button = document.getElementById('browser');
    if (button && 'Notification' in window && Notification.permission === 'granted') {
        button.textContent = 'Notifications du navigateur activées';
        button.disabled = true;
    }
});
