# TicketFlash : règles du projet

Projet étudiant (groupe de 3, 2e année Génie Informatique, Data Science & IA).
Billetterie en ligne : ouverture de vente massive, zéro survente.
Réponds en français, avec des mots simples.

## Priorité des documents

1. Cahier des charges (PDF) : exigences obligatoires
2. Ce fichier `CLAUDE.md` : décisions et corrections validées
3. Synthèse du cours : vocabulaire et notions
4. Plan de travail TicketFlash : propositions seulement. Il contient des erreurs, corrigées ici. En cas de conflit, ce fichier gagne.

Si tu trouves une contradiction, signale-la et attends notre décision avant de coder.

## Méthode de travail

- Une petite tâche à la fois. Ne commence pas la suivante sans notre accord.
- Avant de coder : dis en quelques lignes ce que tu vas créer et pourquoi.
- Après : explique comment tester et le résultat attendu, puis pose 3 questions comme un enseignant et corrige nos réponses.
- Nous devons pouvoir expliquer chaque fichier en soutenance : code simple, sans fonctionnalité non demandée (KISS, YAGNI).
- N'invente jamais une mesure ni un résultat de test. Si un test n'a pas été lancé, dis-le.
- Ne fais pas de commit ni de suppression sans accord.

## Contraintes du sujet

- C1 : 100 000 internautes se connectent à la même minute
- C2 : une place n'est vendue qu'une seule fois
- C3 : une place réservée est bloquée 10 minutes, puis libérée
- C4 : paiement par un tiers lent (jusqu'à 8 s), parfois en panne
- C5 : catalogue consultable même si la vente est saturée
- C6 : protection contre les robots et traçabilité de chaque achat

## Technique

- Java 17, Spring Boot 3.5, Maven
- MySQL 8.4, une base par service (pas PostgreSQL). H2 possible pour démarrer.
- RabbitMQ (ports 5672 et 15672)
- Redis : compteurs de la limitation de débit de la gateway
- Spring Cloud Gateway réactive, BOM Spring Cloud 2025.0.0, port 8080, sans Spring Web
- `docker compose up` doit tout lancer, depuis un démarrage à froid (healthchecks)

## Services

| Service | Responsabilité | Base |
|---|---|---|
| api-gateway | Point d'entrée, routage, limitation de débit, vérification du JWT | aucune |
| catalog-service | Spectacles, plan des places, disponibilité affichée | catalog |
| booking-service | Seule source de vérité : blocage, expiration, vente d'une place | booking |
| payment-service | Paiement, remboursement, historique | payment |
| notification-service | Confirmations. En dernier, seulement si le temps le permet | notification |

Le prestataire de paiement est simulé par un conteneur séparé, pour tester lenteurs et pannes.

## Architecture du code

- Controller -> Service -> Repository, sans saut. Les règles métier sont dans le Service.
- Aucun accès à la base d'un autre service. Aucune classe partagée : chaque service a sa copie des DTO.
- L'API expose des DTO, jamais des entités JPA.
- Erreurs au format `ProblemDetail`, listes paginées, documentation Swagger.
- Serveurs sans état.

## API REST

| Méthode | Route | Service |
|---|---|---|
| POST | `/api/shows` | catalog (crée le spectacle et ses places) |
| GET | `/api/shows` | catalog |
| GET | `/api/shows/{id}/seats` | catalog |
| POST | `/api/bookings` | booking (201, ou 409 si la place est prise) |
| GET | `/api/bookings/{id}` | booking |
| POST | `/api/payments` | payment (202, traitement en arrière-plan) |
| GET | `/api/payments/{bookingId}` | payment |

- `Idempotency-Key` obligatoire sur `POST /api/bookings` et `POST /api/payments`.
- Le prix ne vient jamais du client : booking l'a reçu dans `ShowPublished`.
- Une réservation = une seule place.

## Événements

| Événement | Routing key | Producteur | Consommateurs |
|---|---|---|---|
| ShowPublished | `show.published` | catalog | booking |
| SeatReserved | `seat.reserved` | booking | payment, catalog |
| PaymentCompleted | `payment.completed` | payment | booking |
| PaymentFailed | `payment.failed` | payment | booking |
| SeatReleased | `seat.released` | booking | catalog, payment |
| SeatSold | `seat.sold` | booking | catalog, notification |

- Enveloppe : `eventId` (UUID du message), `type`, `version`, `occurredAt`, `payload`.
- `eventId` désigne uniquement le message. Le spectacle s'appelle `showId`.
- Les événements sur une place portent un `seatVersion` croissant : catalog ignore une version plus ancienne que celle qu'il connaît.

## RabbitMQ

- Exchange topic `ticket.events`, dead-letter exchange `ticket.dlx`
- Une queue durable par service et par événement (ex. `payment.seat-reserved`), chacune avec sa `.dlq`
- Messages JSON persistants, 3 tentatives au maximum, puis dead-letter queue
- Publication seulement après l'enregistrement en base

## Règles métier critiques

Cycle d'une place : `AVAILABLE -> HELD -> SOLD`, ou retour à `AVAILABLE`.

1. **Réserver** : mise à jour atomique, `UPDATE ... WHERE id = ? AND status = 'AVAILABLE'`. 1 ligne modifiée = succès, 0 ligne = 409.
2. **Vendre** : seulement si la place est encore `HELD`, pour cette réservation, et non expirée. Alors booking publie `SeatSold`.
3. **Expirer** : tâche planifiée, mise à jour conditionnelle, puis `SeatReleased`. Sans danger avec plusieurs instances.
4. **Paiement refusé** : la place est libérée tout de suite.
5. **Paiement réussi trop tard** : booking ne vend pas la place et s'assure qu'elle est libérée. Payment rembourse.
6. **Remboursement** : payment rembourse dès qu'une réservation est à la fois libérée et encaissée, quel que soit l'ordre d'arrivée des messages. Il garde donc la trace d'un `SeatReleased` reçu en premier.
7. **Un paiement réussi ne veut pas dire vendu** : catalog et notification écoutent `SeatSold`, jamais `PaymentCompleted`.
8. **Prestataire** : timeout de 10 s (il peut répondre en 8 s) et circuit breaker Resilience4j. Un timeout ne prouve pas l'échec : état `PENDING`, puis vérification.
9. **Double paiement** : `bookingId` unique, aussi envoyé au prestataire comme clé d'idempotence.
10. **Paiement demandé avant l'arrivée de `SeatReserved`** : 409, le client réessaie.
11. **Doublons** : table `processed_event` avec `event_id` en clé primaire, écrite dans la même transaction que le traitement.
12. **Traçabilité** : journal de chaque étape d'achat (qui, quoi, quand).

## Décisions encore ouvertes : demande avant de coder

- Pattern Outbox, au moins dans payment-service, pour ne pas perdre `PaymentCompleted` si le service plante après l'encaissement
- Ports des bases MySQL et des services

## Quatre scénarios à démontrer

1. Flux nominal : réserver, payer, place `SOLD`, catalogue mis à jour
2. Panne : arrêter payment-service, faire 5 réservations, voir les messages en attente, redémarrer
3. Échec : message invalide pour le métier (montant négatif), dead-letter queue après 3 tentatives
4. Doublon : même `eventId` publié deux fois, un seul effet

Test en plus : 100 réservations simultanées de la même place, une seule réussit.
