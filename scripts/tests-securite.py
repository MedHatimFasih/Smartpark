"""Tests de sécurité élémentaires du cahier des charges, sur une application démarrée avec le jeu d'essai.

Accès sans session ni jeton, jeton faux ou expiré, changement de rôle, injection SQL, XSS, CSRF, HTTPS, force brute.
Crée des comptes d'essai : à lancer sur une base de test seulement.

Usage : python scripts/tests-securite.py [https://localhost:8181/smartpark http://localhost:8080/smartpark]
Attendre 5 minutes entre deux essais : le dernier test bloque l'adresse (429).
SMARTPARK_JWT_SECRET, s'il est le même que celui du serveur, ajoute le test du jeton expiré.
"""
import base64
import hashlib
import hmac
import html
import http.cookiejar
import json
import os
import re
import ssl
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

BASE = (sys.argv[1] if len(sys.argv) > 1 else "https://localhost:8181/smartpark").rstrip("/")
HTTP = (sys.argv[2] if len(sys.argv) > 2 else "http://localhost:8080/smartpark").rstrip("/")
TLS = urllib.request.HTTPSHandler(context=ssl._create_unverified_context())  # certificat de démonstration, non reconnu
OPENAPI = Path(__file__).parent.parent / "webapp/src/main/webapp/openapi.json"
PASSWORD = "Test1234!"  # comptes publics du jeu d'essai
RUN = str(int(time.time()))
failures = 0


def check(name, passed, detail=""):
    global failures
    failures += not passed
    print(("OK    " if passed else "ECHEC ") + name + ("" if passed else f" : {detail}"))


def send(opener, method, path, data=None, headers=None):
    request = urllib.request.Request(BASE + path, data, headers or {}, method=method)
    try:
        response = opener.open(request, timeout=30)
    except urllib.error.HTTPError as error:
        response = error
    return response.status, response.read().decode("utf-8", "replace"), response


def api(method, path, body=None, token=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    status, text, _ = send(urllib.request.build_opener(TLS), method, "/api" + path, None if body is None else json.dumps(body).encode(), headers)
    return status, text


def token_of(email, password=PASSWORD):
    status, text = api("POST", "/auth/login", {"email": email, "password": password})
    return json.loads(text)["accessToken"] if status == 200 else None


def browser():
    jar = http.cookiejar.CookieJar()
    return urllib.request.build_opener(TLS, urllib.request.HTTPCookieProcessor(jar)), jar


def web_login(opener, email, password=PASSWORD):
    send(opener, "GET", "/profile.xhtml")
    form = urllib.parse.urlencode({"j_username": email, "j_password": password}).encode()
    return send(opener, "POST", "/j_security_check", form)[1]


def session_id(jar):
    return next((c.value for c in jar if c.name == "JSESSIONID"), None)


def new_driver(name, label):
    email = f"{label}{RUN}@smartpark.test"
    status, text = api("POST", "/auth/register", {"fullName": name, "email": email, "password": PASSWORD})
    check(f"compte d'essai {label} créé", status == 201, (status, text))
    return email


def signed(claims, secret, algorithm="HS256"):
    part = lambda data: base64.urlsafe_b64encode(data).rstrip(b"=").decode()
    content = part(json.dumps({"alg": algorithm}).encode()) + "." + part(json.dumps(claims).encode())
    return content + "." + ("" if algorithm == "none" else part(hmac.new(secret, content.encode(), hashlib.sha256).digest()))


def access_control():
    paths = json.loads(OPENAPI.read_text("utf-8"))["paths"]
    opened, tested = [], 0
    for path, operations in paths.items():
        for method, operation in operations.items():
            if operation.get("security") == []:
                continue
            url = re.sub(r"\{direction\}", "entry", path.removeprefix("/api"))
            status, _ = api(method.upper(), re.sub(r"\{\w+\}", "1", url), None if method in ("get", "delete") else {})
            tested += 1
            if status != 401:
                opened.append((method, path, status))
    check(f"{tested} routes protégées refusent un appel sans jeton", tested > 0 and not opened, opened)

    for page in ("driver/reservations", "manager/dashboard", "manager/reservations", "agent/scan", "admin/users", "profile"):
        _, text, _ = send(browser()[0], "GET", f"/{page}.xhtml")
        check(f"page {page} sans session : connexion demandée", 'name="j_password"' in text, text[:200])


def tokens(driver):
    header, payload, signature = driver.split(".")
    subject = json.loads(base64.urlsafe_b64decode(payload + "=" * (-len(payload) % 4)))["sub"]
    check("jeton valide accepté", api("GET", "/users/me", token=driver)[0] == 200)
    later = int(time.time()) + 600
    forged = {
        "modifié (autre compte)": ".".join((header, signed({"sub": "1", "exp": later}, b"x").split(".")[1], signature)),
        "signé avec une autre clé": signed({"sub": subject, "exp": later}, b"x" * 32),
        "sans signature (alg none)": signed({"sub": subject, "exp": later}, b"", "none"),
        "illisible": "abc",
    }
    secret = os.environ.get("SMARTPARK_JWT_SECRET")
    if secret:
        key = base64.b64decode(secret)
        check("clé de test identique à celle du serveur", api("GET", "/users/me", token=signed({"sub": subject, "exp": later}, key))[0] == 200)
        forged["expiré"] = signed({"sub": subject, "exp": int(time.time()) - 60}, key)
    else:
        print("      jeton expiré non testé : SMARTPARK_JWT_SECRET absent")
    for name, token in forged.items():
        status, text = api("GET", "/users/me", token=token)
        check(f"jeton {name} : 401", status == 401, (status, text))


def roles(driver, agent, manager):
    routes = (("GET", "/users", None), ("POST", "/users", {"fullName": "X", "email": f"x{RUN}@smartpark.test", "password": PASSWORD, "role": "ADMIN"}),
              ("DELETE", "/parkings/1", None))
    for who, token in (("conducteur", driver), ("agent", agent), ("gestionnaire", manager)):
        for method, path, body in routes:
            status, text = api(method, path, body, token)
            check(f"{who} : {method} {path} interdit", status == 403, (status, text))
    for path in ("/payments", "/dashboard/overview", "/incidents", "/manager/alerts"):
        status, text = api("GET", path, token=driver)
        check(f"conducteur : GET {path} interdit", status == 403, (status, text))

    status, text = api("POST", "/auth/register", {"fullName": "Pirate", "email": f"pirate{RUN}@smartpark.test", "password": PASSWORD, "role": "ADMIN"})
    pirate = token_of(f"pirate{RUN}@smartpark.test")
    role = json.loads(api("GET", "/users/me", token=pirate)[1])["user"]["role"] if pirate else None
    check("s'inscrire avec le rôle ADMIN donne un conducteur ou une erreur", role in (None, "DRIVER"), (status, role))

    opener, _ = browser()
    web_login(opener, "driver@smartpark.test")
    for page in ("admin/users", "manager/dashboard", "agent/scan"):
        status, _, _ = send(opener, "GET", f"/{page}.xhtml")
        check(f"conducteur : page {page} interdite", status == 403, status)


def injections(driver):
    for text in ("' OR '1'='1", "admin@smartpark.test' -- ", "admin@smartpark.test'/*"):
        status, body = api("POST", "/auth/login", {"email": text, "password": text})
        check(f"injection SQL dans la connexion : {text}", status in (400, 401), (status, body))
    status, body = api("GET", "/parkings?q=" + urllib.parse.quote("zzz' OR '1'='1"), token=driver)
    check("injection SQL dans la recherche : aucun parking", status == 200 and json.loads(body)["items"] == [], (status, body[:200]))

    script = f"<script>alert({RUN})</script>"
    email = new_driver(script, "xss")
    opener, _ = browser()
    web_login(opener, email)
    page = send(opener, "GET", "/profile.xhtml")[1]
    check("XSS : le nom est affiché comme du texte", script not in page and script in html.unescape(page), page[:200])


def forms():
    email = new_driver("Nom Initial", "csrf")
    opener, jar = browser()
    send(opener, "GET", "/profile.xhtml")
    before = session_id(jar)
    web_login(opener, email)
    check("identifiant de session changé à la connexion", before and session_id(jar) and before != session_id(jar))
    cookie = next(c for c in jar if c.name == "JSESSIONID")
    check("cookie de session invisible pour JavaScript (HttpOnly)", cookie.has_nonstandard_attr("HttpOnly") or cookie.has_nonstandard_attr("httponly"))
    check("cookie de session envoyé seulement en HTTPS (Secure)", cookie.secure)
    check("cookie de session jamais envoyé depuis un autre site (SameSite=Strict)", str(cookie.get_nonstandard_attr("SameSite")).lower() == "strict")
    for path in ("/login.xhtml", "/inconnue.xhtml", "/resources/css/app.css", "/api/health"):
        headers = send(opener, "GET", path)[2].headers
        check("en-têtes de sécurité, sans version du serveur : " + path, "default-src 'self'" in headers.get("Content-Security-Policy", "")
              and headers.get("X-Content-Type-Options") == "nosniff" and "Payara" not in str(headers), str(headers))
    expired = urllib.parse.urlencode({"profile": "profile", "jakarta.faces.ViewState": "1:2"}).encode()
    for name, method, path, data, title in (("404", "GET", "/inconnue.xhtml", None, "Page introuvable"), ("403", "GET", "/admin/users.xhtml", None, "Accès refusé"),
                                            ("formulaire expiré", "POST", "/profile.xhtml", expired, "Page expirée")):
        _, text, _ = send(opener, method, path, data)
        check(f"page d'erreur {name} sans détail technique", title in text and "Payara" not in text and "java" not in text.lower(), text[:200])
    form = {"profile": "profile", "profile:fullName": "Nom Change", "profile:save": "x"}
    page = send(opener, "GET", "/profile.xhtml")[1]
    real = html.unescape(re.search(r'name="jakarta.faces.ViewState"[^>]*value="([^"]*)"', page[page.index('id="profile"'):])[1])
    # Le vrai jeton en dernier : prouve que les deux premiers essais ont échoué à cause du jeton
    for name, state, expected in (("sans jeton de formulaire", {}, "Nom Initial"),
                                  ("avec un faux jeton", {"jakarta.faces.ViewState": "123:456"}, "Nom Initial"),
                                  ("avec le vrai jeton", {"jakarta.faces.ViewState": real}, "Nom Change")):
        send(opener, "POST", "/profile.xhtml", urllib.parse.urlencode(form | state).encode())
        name_now = json.loads(api("GET", "/users/me", token=token_of(email))[1])["user"]["fullName"]
        check(f"CSRF : formulaire {name} {'ignoré' if expected == 'Nom Initial' else 'accepté'}", name_now == expected, name_now)


def https_only():
    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, *args):
            return None
    opener = urllib.request.build_opener(NoRedirect)
    for path in ("/index.xhtml", "/login.xhtml", "/driver/reservations.xhtml", "/api/health", "/api/parkings"):
        try:
            answer = opener.open(HTTP + path, timeout=30)
        except urllib.error.HTTPError as error:
            answer = error
        target = answer.headers.get("Location", "")
        check(f"HTTP {path} renvoyé vers HTTPS", answer.status in (301, 302, 307, 308) and target.startswith(BASE), (answer.status, target))


def brute_force():
    email = new_driver("Force Brute", "brute")
    for _ in range(5):
        token_of(email, "mauvais-mot-de-passe")
    check("force brute : compte bloqué après 5 échecs", token_of(email) is None)
    known = api("POST", "/auth/login", {"email": "driver2@smartpark.test", "password": "faux"})
    unknown = api("POST", "/auth/login", {"email": f"inconnu{RUN}@smartpark.test", "password": "faux"})
    message = lambda answer: (answer[0], json.loads(answer[1])["message"])
    check("même réponse pour un compte connu ou inconnu", message(known) == message(unknown), (known, unknown))

    # En dernier : bloque toute connexion depuis cette adresse pendant 5 minutes
    codes = [api("POST", "/auth/login", {"email": f"inconnu{i}{RUN}@smartpark.test", "password": "faux"})[0] for i in range(20)]
    check("force brute sur plusieurs comptes : 429", codes[0] == 401 and codes[-1] == 429, codes)
    check("429 aussi avec le bon mot de passe", api("POST", "/auth/login", {"email": "driver@smartpark.test", "password": PASSWORD})[0] == 429)
    check("page de connexion : blocage expliqué", "Trop de connexions" in web_login(browser()[0], "driver@smartpark.test"))


def main():
    driver, agent, manager = (token_of(f"{role}@smartpark.test") for role in ("driver", "agent", "manager"))
    if not (driver and agent and manager):
        sys.exit("Connexion impossible : le serveur doit être démarré avec le jeu d'essai de database/seed")
    https_only()
    access_control()
    tokens(driver)
    roles(driver, agent, manager)
    injections(driver)
    forms()
    brute_force()
    print(f"\n{failures} échec(s)")
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
