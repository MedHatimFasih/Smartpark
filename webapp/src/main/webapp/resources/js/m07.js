/* M7 - Scan du QR par la caméra (html5-qrcode). La caméra exige HTTPS, sauf sur localhost. */

var smartparkReader = null;

/** Démarre ou arrête la caméra. Elle s'arrête après chaque lecture : un QR resté devant l'objectif n'est pas envoyé deux fois. */
function smartparkCamera(button) {
    var status = document.getElementById('camera-status');
    if (smartparkReader) {
        smartparkStopCamera(button);
        return;
    }
    if (!navigator.mediaDevices || !window.Html5Qrcode) {
        status.textContent = 'Caméra indisponible (HTTPS obligatoire) : saisissez le code à la main.';
        return;
    }
    button.disabled = true;
    status.textContent = '';
    smartparkReader = new Html5Qrcode('reader');
    var read = false;
    smartparkReader.start({ facingMode: 'environment' }, { fps: 10, qrbox: 240 }, function (text) {
        if (read) {
            return;
        }
        read = true;
        smartparkStopCamera(button);
        document.getElementById('scan:token').value = text;
        document.getElementById('scan:send').click();
    }, function () { /* image sans QR : on continue */ }).then(function () {
        button.disabled = false;
        button.textContent = 'Arrêter la caméra';
    }, function () {
        smartparkReader = null;
        button.disabled = false;
        status.textContent = 'Caméra refusée ou absente : saisissez le code à la main.';
    });
}

function smartparkStopCamera(button) {
    var reader = smartparkReader;
    smartparkReader = null;
    button.disabled = true;
    reader.stop().then(function () { reader.clear(); }).finally(function () {
        button.disabled = false;
        button.textContent = 'Démarrer la caméra';
    });
}

/** Bloque les boutons pendant l'envoi : un double clic enverrait le même QR deux fois et créerait un faux incident. */
function smartparkScanBusy(event) {
    document.querySelectorAll('.scan-form input[type=submit]').forEach(function (b) { b.disabled = event.status === 'begin'; });
}
