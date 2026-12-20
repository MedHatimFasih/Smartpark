# Travailler à deux avec Git

## Une seule fois : Ahmed publie le projet

Créer un dépôt vide `smartpark` sur GitHub, puis dans le dossier du projet :

```
git init -b main
git add .
git status
git commit -m "chore: architecture initiale du projet"
git remote add origin <url-du-dépôt>
git push -u origin main
git tag v0.1
git push origin v0.1
git switch -c develop
git push -u origin develop
```

Avant le commit, `git status` ne doit pas montrer `config/local.properties`.
Ensuite, sur GitHub : inviter Idriss et protéger `main` et `develop` (Pull Request obligatoire, 1 approbation).

## Une seule fois : Idriss récupère le projet

```
git clone <url-du-dépôt>
cd smartpark
git switch develop
```

Puis suivre « Démarrer » dans README.md, avec son propre `config/local.properties`.

## Pour chaque tâche

```
git switch develop
git pull
git switch -c feature/m2-liste-parkings
# coder, tester
git add webapp/src
git commit -m "feat(m2): ajoute la liste des parkings"
git fetch origin
git merge origin/develop
git push -u origin feature/m2-liste-parkings
```

Ouvrir une Pull Request vers `develop`. L'autre développeur la relit et la fusionne.

## Fichiers partagés

`pom.xml`, `web.xml`, `persistence.xml`, `faces-config.xml`, `layout.xhtml`, `common/`, `contract/` et `install.sql` :
prévenir l'autre, puis faire une petite branche `chore/...` fusionnée tout de suite.

## En cas de conflit

1. Dans IntelliJ : `Git > Resolve Conflicts > Merge`.
2. Garder les deux modifications si elles sont utiles. En cas de doute, appeler l'autre.
3. Relancer l'application et les tests, puis faire le commit.
4. Pour annuler : `git merge --abort`.
