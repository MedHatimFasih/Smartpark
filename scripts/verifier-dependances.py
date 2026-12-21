"""Cherche les failles connues des bibliothèques livrées dans le WAR (base publique OSV : https://osv.dev).

Usage : python scripts/verifier-dependances.py webapp/target/smartpark.war
Code de sortie 1 s'il y a une faille grave (HIGH ou CRITICAL) ; les autres sont seulement affichées.
"""
import io
import json
import re
import sys
import urllib.request
import zipfile

API = "https://api.osv.dev/v1/"
# Jars sans pom.properties : groupe Maven à donner ici
GROUPS = {"jcommander": "com.beust", "mysql-connector-j": "com.mysql"}


def call(path, body=None):
    request = urllib.request.Request(API + path, json.dumps(body).encode() if body else None, {"Content-Type": "application/json"})
    with urllib.request.urlopen(request, timeout=30) as response:
        return json.load(response)


def libraries(war):
    """(groupe:artefact, version) de chaque jar, lus dans son pom.properties ; sinon, dans son nom et GROUPS."""
    found, unknown = set(), []
    with zipfile.ZipFile(war) as archive:
        for name in archive.namelist():
            if not re.fullmatch(r"WEB-INF/lib/.+\.jar", name):
                continue
            with zipfile.ZipFile(io.BytesIO(archive.read(name))) as jar:
                poms = [n for n in jar.namelist() if n.endswith("/pom.properties")]
                for pom in poms:
                    p = dict(line.split("=", 1) for line in jar.read(pom).decode().splitlines() if "=" in line)
                    found.add((p["groupId"].strip() + ":" + p["artifactId"].strip(), p["version"].strip()))
                artifact, version = re.fullmatch(r"(.+?)-(\d.*)\.jar", name.rsplit("/", 1)[1]).groups()
                if not poms and artifact in GROUPS:
                    found.add((GROUPS[artifact] + ":" + artifact, version))
                elif not poms:
                    unknown.append(artifact)
    return sorted(found), unknown


def main(war):
    libs, unknown = libraries(war)
    if not libs:
        sys.exit("Aucune bibliothèque trouvée dans " + war)
    answers = call("querybatch", {"queries": [{"package": {"ecosystem": "Maven", "name": n}, "version": v} for n, v in libs]})["results"]
    serious = 0
    for (name, version), answer in zip(libs, answers, strict=True):
        for vuln in answer.get("vulns", []):
            detail = call("vulns/" + vuln["id"])
            level = detail.get("database_specific", {}).get("severity", "INCONNUE")
            fixed = sorted({e["fixed"] for a in detail.get("affected", []) if a.get("package", {}).get("name") == name
                            for r in a.get("ranges", []) for e in r.get("events", []) if "fixed" in e})
            serious += level in ("HIGH", "CRITICAL")
            print(f"[{level}] {name} {version} : {vuln['id']} {detail.get('summary', '')} (corrigé dans : {', '.join(fixed) or '?'})")
    print(f"{len(libs)} bibliothèques vérifiées, {serious} faille(s) grave(s).")
    if unknown:
        print("Non vérifiées, à ajouter dans GROUPS : " + ", ".join(unknown))
    return 1 if serious or unknown else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1]))
