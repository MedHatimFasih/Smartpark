# Hibernate sur Payara

Le projet démarre avec le fournisseur JPA de Payara (EclipseLink). C'est le repli prévu dans le cahier des charges.
Le code utilise seulement `jakarta.persistence`, donc il reste le même avec Hibernate.

Pour l'essai (spike) du Sprint 1, sur une branche `chore/hibernate` :

1. Ajouter la dépendance `org.hibernate.orm:hibernate-core` (version 6) dans `webapp/pom.xml`.
2. Ajouter dans `persistence.xml`, avant `<jta-data-source>` :
   `<provider>org.hibernate.jpa.HibernatePersistenceProvider</provider>`
3. Lancer l'application et vérifier `GET /smartpark/api/health`.
4. Si l'application démarre et que la connexion fonctionne, fusionner. Sinon, garder EclipseLink.
