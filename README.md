# TicketFlash

Billetterie en ligne : ouverture de vente massive, zéro survente. Projet d'architecture logicielle, sujet 2.

![Vue logique](docs/uml/vue-logique.svg)

## Lancer le projet

Il faut seulement **Docker Desktop** (démarré). Java et Maven ne sont pas nécessaires : la compilation se fait dans Docker, avec Java 17.

```powershell
docker compose up -d --build --wait
```

Avec les confirmations au client (deux conteneurs de plus) :

```powershell
docker compose --profile notification up -d --build --wait
```

| Action | Commande |
|---|---|
| Voir l'état | `docker compose ps` |
| Arrêter, garder les données | `docker compose --profile notification down` |
| Repartir de zéro (**efface les données de TicketFlash**) | `docker compose --profile notification down -v` |

### Port 8080 déjà pris ?

Copier `.env.example` en `.env` et choisir `GATEWAY_PORT`. Les scripts lisent ce fichier.
Pour savoir qui occupe le port : `Get-NetTCPConnection -LocalPort 8080 -State Listen`.
Sur un PC avec Oracle XE, c'est souvent son listener (service `OracleXETNSListener`).

## Ports

| Composant | Port | Remarque |
|---|---|---|
| **api-gateway** | 8080 | seul point d'entrée normal |
| catalog-service | 8081 | Swagger : http://localhost:8081/swagger-ui.html |
| booking-service | 8082 | Swagger : http://localhost:8082/swagger-ui.html |
| payment-service | 8083 | Swagger : http://localhost:8083/swagger-ui.html |
| notification-service | 8084 | option |
| payment-provider | 8090 | prestataire simulé |
| MySQL catalog, booking, payment, notification | 3307, 3308, 3309, 3310 | `ticket` / `ticket` |
| RabbitMQ | 5672, 15672 | console http://localhost:15672, `ticket` / `ticket` |

Tous les ports sont limités à ce PC (127.0.0.1). Les ports 8081 à 8084 contournent la vérification du JWT : ils servent au développement et seraient fermés en production.

## Routes

| Méthode | Route | Accès | Réponses |
|---|---|---|---|
| POST | `/api/shows` | rôle ORGANIZER | 201, 400, 403 |
| GET | `/api/shows?page=0&size=20` | public | 200 |
| GET | `/api/shows/{id}/seats` | public | 200, 404 |
| POST | `/api/bookings` | connecté + `Idempotency-Key` | 201, 404, 409, 422 |
| GET | `/api/bookings/{id}` | propriétaire | 200, 404 |
| POST | `/api/payments` | connecté + `Idempotency-Key` | 202, 403, 409 |
| GET | `/api/payments/{bookingId}` | propriétaire | 200, 404 |

Aussi : 401 sans JWT valide, 429 si trop de requêtes, 503 si un service est arrêté. Les erreurs des services et le 503 sont au format `ProblemDetail`.

## Exemples de requêtes

```powershell
. .\scripts\common.ps1      # fonctions Invoke-Api et New-Token

# Créer un spectacle (organisateur)
Invoke-Api POST '/api/shows' 'olivia' @{ title='Concert'; venue='Stade'; startsAt='2030-06-01T20:00:00Z'; price=60; rows=2; seatsPerRow=10 } @('ORGANIZER')

# Consulter (sans compte)
(Invoke-Api GET '/api/shows').Body.content

# Réserver, payer, suivre
$b = Invoke-Api POST '/api/bookings' 'alice' @{ seatId = 1 }
Invoke-Api POST '/api/payments' 'alice' @{ bookingId = $b.Body.id }
(Invoke-Api GET "/api/payments/$($b.Body.id)" 'alice').Body.history
```

Il n'y a pas de page de connexion : `New-Token` fabrique un JWT de démonstration avec le secret partagé.

## Les quatre scénarios

```powershell
powershell -ExecutionPolicy Bypass -File scripts\1-nominal.ps1
powershell -ExecutionPolicy Bypass -File scripts\2-panne.ps1
powershell -ExecutionPolicy Bypass -File scripts\3-echec.ps1
powershell -ExecutionPolicy Bypass -File scripts\4-doublon.ps1
powershell -ExecutionPolicy Bypass -File scripts\5-bonus-foule-et-robot.ps1
```

Lancer les scripts **un par un** : ils comptent les messages des mêmes queues. Chacun affiche `[OK]` ou `[ECHEC]` et s'arrête au premier échec.

### Régler le prestataire de paiement

```powershell
curl.exe -X PUT http://localhost:8090/mode/SLOW
```

| Mode | Effet |
|---|---|
| NORMAL | répond tout de suite |
| SLOW | encaisse, répond après 8 s |
| TIMEOUT | encaisse, répond après 12 s, donc trop tard (limite : 10 s) |
| DOWN | erreur 503 : le circuit breaker s'ouvre après 5 échecs |
| DECLINE | paiement refusé |

Voir le circuit breaker : http://localhost:8083/actuator/circuitbreakers

### Montrer l'expiration sans attendre 10 minutes

```powershell
$env:HOLD_DURATION='30s'; docker compose up -d --wait booking-service
Remove-Item Env:HOLD_DURATION; docker compose up -d --wait booking-service   # retour à 10 minutes
```

## Tests automatiques

Docker démarré et un JDK 17 ou plus récent. Les tests lancent de vrais MySQL, RabbitMQ et Redis temporaires (Testcontainers).

```powershell
cd booking-service; .\mvnw.cmd test
```

| Projet | Tests | Ce qui est vérifié |
|---|---|---|
| booking-service | 13 | 100 réservations simultanées, expiration, paiement tardif, doublon, Outbox, dead-letter queue |
| payment-service | 12 | timeout, circuit breaker, remboursement, désordre, doublon, montant négatif |
| catalog-service | 6 | création, pagination, message en retard, dead-letter queue |
| api-gateway | 6 | JWT, rôles, faux `X-User-Id`, 429, 503 |
| notification-service | 1 | un doublon ne prévient pas deux fois |

## Documentation

- [Dossier de la partie A (PDF)](docs/Dossier-Partie-A-TicketFlash.pdf), généré par `docs\dossier\generer-pdf.ps1`
- [Catalogue des événements et topologie RabbitMQ](docs/evenements.md)
- [Préparation de la soutenance](SOUTENANCE.md)
- [Avancement](PROGRESS.md)

## Le code respecte-t-il la partie A ?

Oui pour la vue logique : mêmes composants, mêmes noms, mêmes événements, une base par service.
La vue physique est une cible : la démonstration utilise une seule instance de chaque service.

## Limites connues

- Aucun test de charge à 100 000 connexions : le dimensionnement du dossier repose sur des hypothèses.
- Pas de serveur d'identité, de TLS, de CAPTCHA ni de file d'attente virtuelle.
- Un message en dead-letter queue se traite à la main, dans la console RabbitMQ.
- Le prestataire simulé garde ses données en mémoire : ne pas le redémarrer pendant un paiement en cours.
- Les tables `outbox_event` et `processed_event` ne sont jamais purgées.
- Si Redis tombe, la gateway laisse passer les requêtes sans limite de débit.
