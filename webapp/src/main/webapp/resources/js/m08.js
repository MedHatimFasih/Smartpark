/* M8 - Paiement simulé : mise en forme du numéro de carte (groupes de 4 chiffres) et effacement à la fermeture.
 * Responsable : Idriss. Le numéro complet n'est jamais conservé : le serveur ne garde que les 4 derniers chiffres. */
var M08 = (function () {
    'use strict';

    function format(input) {
        var digits = input.value.replace(/\D/g, '').slice(0, 16);
        input.value = digits.replace(/(\d{4})(?=\d)/g, '$1 ');
    }

    function bind() {
        document.addEventListener('input', function (event) {
            if (event.target && event.target.classList && event.target.classList.contains('m08-card')) {
                format(event.target);
            }
        });
    }

    function clearCard() {
        document.querySelectorAll('#payForm input').forEach(function (input) {
            if (input.type !== 'hidden') { input.value = ''; }
        });
    }

    bind();
    return { clearCard: clearCard };
})();
