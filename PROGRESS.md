# Avancement (26 décembre 2026)

| Étape | État | Preuve |
|---|---|---|
| 1. Java, Git, Docker | Fait | JDK 19 sur le PC (pas de JDK 17) ; compilation `release 17` et conteneurs en Java 17 |
| 2. docker-compose et squelettes | Fait | Démarrage à froid réussi |
| 3. booking, payment, catalog, gateway | Fait | Tests ci-dessous |
| 4. Résilience | Fait | retry, dead-letter queues, doublons, circuit breaker, 429 : tous testés |
| 5. Tests automatiques | Fait | 38 tests réussis |
| 6. Scripts des 4 scénarios | Fait | 4 réussis sur 4, plus un bonus |
| 7. README, événements, schéma RabbitMQ | Fait | `README.md`, `docs/evenements.md` |
| 8. Dossier de la partie A | Fait | PDF de 15 pages ; **noms de l'équipe à compléter** |
| 9. SOUTENANCE.md | Fait | 20 questions |
| Option : notification-service | Fait | Profil Docker `notification` |

## Résultats des tests

booking 13, payment 12, catalog 6, gateway 6, notification 1. Aucun échec.

## Dernier démarrage à froid

Volumes effacés, puis `docker compose --profile notification up -d --build --wait` : 1 min 16 s, images de base et dépendances déjà téléchargées.
Les 4 scénarios et le bonus ont réussi ensuite. Mémoire des 12 conteneurs : environ 2 Go.

## Vérifié à la main, sans script

- Prestataire en mode TIMEOUT et blocage réduit à 12 s : place libérée, puis paiement remboursé.
- Prestataire en mode SLOW (8 s) : vente confirmée.

## Non fait, non vérifié

- Test de charge (C1, attribut « performance ») : jamais lancé.
- Plusieurs instances d'un même service en même temps : prévu dans le code, jamais essayé.
- TLS, répliques, supervision, CAPTCHA, serveur d'identité : cible de production, décrite dans le dossier.

## Écarts à connaître

- `01-analyse.md` n'a pas été trouvé : l'analyse vient du cahier des charges et de `CLAUDE.md`.
- `CLAUDE.md` remplace le plan de travail : MySQL au lieu de PostgreSQL, `SeatSold` et `ShowPublished` ajoutés.
- Matrice : avec 1 en disponibilité, le monolithe en couches passe de 46 à 51 points, à égalité avec le modulaire.
- Port 8080 occupé sur ce PC par Oracle XE : `.env` local avec `GATEWAY_PORT=8088`.
