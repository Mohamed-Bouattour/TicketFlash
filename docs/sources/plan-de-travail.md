# TicketFlash : plan de travail du projet (sujet 2)

## 0. Le sujet
Vente de places de concerts et de matchs. **Défi dominant : ouverture de vente massive, zéro survente.**

Contraintes (les chiffres sont adaptables, pas les contraintes) :
- C1 : 100 000 internautes se connectent à la même minute
- C2 : une place n'est vendue qu'une seule fois
- C3 : une place réservée est bloquée 10 minutes, puis libérée
- C4 : paiement par un tiers lent (jusqu'à 8 s), parfois en panne
- C5 : catalogue consultable même si la vente est saturée
- C6 : protection contre les robots et traçabilité de chaque achat

Équipe de 2 ou 3 étudiants. Le sujet doit être validé par l'enseignant.

---

## PARTIE A : étude architecturale

### A1. Analyser
**Acteurs** : client, organisateur, administrateur, prestataire de paiement.

**Cas d'utilisation (8 au plus)**
1. Consulter les événements
2. Voir les places disponibles
3. Réserver une place
4. Payer une réservation
5. Recevoir la confirmation
6. Créer un événement et ses places
7. Libérer les réservations expirées
8. Consulter l'historique des achats

**Exigences prioritaires** : réserver sans survente, expirer après 10 min, payer, tracer.

**Attributs de qualité, classés**

| # | Attribut | Scénario | Cible |
|---|---|---|---|
| 1 | Cohérence | 1 000 clients demandent la même place | un seul réussit |
| 2 | Disponibilité | Paiement ou réservation en panne | catalogue toujours consultable |
| 3 | Performance | 100 000 connexions en 1 minute | 95 % des lectures sous 1 s |
| 4 | Sécurité | Un robot envoie des centaines de requêtes | requêtes bloquées (429), achats tracés |
| 5 | Modifiabilité | Changer de prestataire de paiement | seul payment-service est modifié |

**Contraintes** : Spring Boot, RabbitMQ, petite équipe, 7 semaines, budget (hypothèse à écrire), données personnelles et de paiement à protéger.

### A2. Trois styles candidats
1. **Monolithe en couches** : simple, une base, un déploiement
2. **Monolithe modulaire** : modules catalogue, réservation, paiement
3. **Microservices + événements** : une base par service, gateway, RabbitMQ

Écartés d'emblée : SOA (bus et gouvernance trop lourds), MVC seul (n'organise que l'interface).

### A3. Matrice pondérée (notes de 0 à 3, poids de 1 à 5)

| Critère | Poids | Couches | Modulaire | Microservices | Justification |
|---|---|---|---|---|---|
| Scalabilité | 5 | 1 | 1 | 3 | C1 : dimensionner le catalogue seul |
| Disponibilité, pannes | 5 | 0 | 1 | 3 | C4, C5 : isoler le paiement |
| Cohérence | 5 | 3 | 3 | 2 | C2 : locale à la réservation, à terme ailleurs |
| Délai | 2 | 3 | 3 | 1 | Plus de composants à construire |
| Compétences | 2 | 3 | 2 | 1 | Équipe étudiante |
| Coût | 3 | 2 | 2 | 1 | Broker et plusieurs bases |
| Évolutivité | 2 | 1 | 2 | 3 | Services modifiables séparément |
| Sécurité | 3 | 2 | 2 | 2 | Protections possibles dans les trois |
| **Total** | | **46** | **51** | **59** | |

- [ ] Rédiger une phrase pour **chaque note**, liée à une contrainte
- [ ] Test de sensibilité : avec un poids 2 pour la scalabilité et la disponibilité, les totaux deviennent 43, 45, 41. Le monolithe modulaire gagne. **C1, C4 et C5 sont donc les arguments à défendre.**

**Fiche de décision**
- **Contexte** : pic de 100 000 connexions, zéro survente, paiement lent et instable
- **Décision** : microservices (catalogue, réservation, paiement, notification) avec API Gateway et événements RabbitMQ
- **Alternatives écartées** : les monolithes ne permettent pas de dimensionner le catalogue seul ; une saturation ou une panne peut tout toucher
- **Conséquences** : pannes isolées ; prix à payer : cohérence à terme, doublons à gérer, broker à exploiter
- **Réexamen** : si les pics disparaissent ou si l'équipe se réduit, revenir au monolithe modulaire

### A4. Vue logique

```mermaid
flowchart LR
  C[Client] -->|REST| G[api-gateway]
  G --> CAT[catalog-service]
  G --> BOO[booking-service]
  G --> PAY[payment-service]
  BOO -->|SeatReserved, SeatReleased| MQ[(RabbitMQ)]
  PAY -->|PaymentCompleted, PaymentFailed| MQ
  MQ -->|SeatReserved| PAY
  MQ -->|PaymentCompleted, PaymentFailed| BOO
  MQ -->|SeatReserved, SeatReleased, PaymentCompleted| CAT
  MQ -->|PaymentCompleted| NOT[notification-service]
  PAY -->|HTTP| EXT[Prestataire simulé]
```

| Composant | Responsabilité | Données possédées |
|---|---|---|
| api-gateway | Point d'entrée, routage, limitation | aucune |
| catalog-service | Événements, plan des places, disponibilité affichée | base catalogue |
| booking-service | **Source de vérité** des places, blocage, expiration | base réservations |
| payment-service | Paiement et historique | base paiements |
| notification-service (option) | Confirmations | base notifications |

- [ ] Ajouter titre, légende et explication au diagramme (UML ou C4)
- [ ] Distinguer les appels synchrones et asynchrones

### A5. Vue physique

```mermaid
flowchart LR
  C[Clients] --> LB[Répartiteur TLS]
  subgraph Zone publique
    LB --> G[api-gateway x3]
  end
  subgraph Zone interne
    G --> CAT[catalog-service x10]
    G --> BOO[booking-service x4]
    G --> PAY[payment-service x8]
    CAT --> R[(Cache Redis)]
    CAT --> DB1[(Base catalogue + réplique)]
    BOO --> DB2[(Base réservations + réplique)]
    PAY --> DB3[(Base paiements + réplique)]
    MQ[(RabbitMQ 3 nœuds)]
    NOT[notification-service x2] --> DB4[(Base notifications)]
    CAT <--> MQ
    BOO <--> MQ
    PAY <--> MQ
    MQ --> NOT
  end
```

**Dimensionnement (hypothèses à remplacer par des mesures)**

| Composant | Charge au pic | Capacité par instance | Instances (avec 1 de marge) |
|---|---|---|---|
| catalogue | 100 000 × 5 requêtes / 60 s ≈ 8 300 req/s | 1 000 req/s avec cache | 10 |
| réservation | 30 000 tentatives / 60 s = 500 req/s | 200 req/s | 4 |
| paiement | 170 paiements/s × 8 s ≈ 1 360 appels simultanés | 200 appels simultanés | 8 |
| gateway | ≈ 9 000 req/s | 5 000 req/s | 3 |

À traiter aussi dans le dossier :
- [ ] Panne d'un nœud : que se passe-t-il, composant par composant ?
- [ ] Chiffrement (TLS) et authentification (par exemple JWT à la gateway)
- [ ] Anti-robots : limitation de débit, CAPTCHA, file d'attente virtuelle
- [ ] Sauvegardes, journaux, métriques, alertes
- [ ] Coût approximatif (tarifs d'un hébergeur, pic et hors pic)
- [ ] Déploiement sans interruption (rolling update)

---

## PARTIE B : réalisation

### B1. Exigences minimales
- [ ] Au moins 2 microservices (ici 3, plus 1 optionnel), Spring Boot 3.5, Java 17
- [ ] Une base par service (H2 pour démarrer, PostgreSQL ou MySQL au rendu)
- [ ] Spring Cloud Gateway sur le port 8080
- [ ] Au moins 3 types d'événements (ici 4)
- [ ] Au moins une requête REST synchrone via la gateway
- [ ] Résilience : panne, doublons, messages en échec
- [ ] docker-compose, README, requêtes de test

### B2. Dépendances
- **Gateway** : `spring-cloud-starter-gateway-server-webflux`, Actuator, BOM Spring Cloud 2025.0.0. **Pas de Spring Web.**
- **Services** : Web, Data JPA, AMQP, Validation, Actuator, pilote de base

### B3. API REST

| Méthode | Route | Service |
|---|---|---|
| GET | `/api/events` | catalog |
| GET | `/api/events/{id}/seats` | catalog |
| POST | `/api/bookings` | booking |
| GET | `/api/bookings/{id}` | booking |
| POST | `/api/payments` | payment (répond 202, traitement en arrière-plan) |
| GET | `/api/payments/{bookingId}` | payment |

### B4. Événements

| Événement | Routing key | Producteur | Consommateurs |
|---|---|---|---|
| SeatReserved | `seat.reserved` | booking | payment, catalog |
| SeatReleased | `seat.released` | booking | catalog |
| PaymentCompleted | `payment.completed` | payment | booking, catalog, notification |
| PaymentFailed | `payment.failed` | payment | booking |

```json
{
  "eventId": "uuid-unique",
  "type": "SeatReserved",
  "version": 1,
  "occurredAt": "2026-12-26T14:30:00Z",
  "payload": { "bookingId": 42, "eventId": 7, "seatId": 125, "amount": 60.0 }
}
```

Chaque service a sa propre copie des DTO (aucune classe partagée).

### B5. Topologie RabbitMQ
- Exchange topic `ticket.events` (équivalent de `shop.events` du cahier)
- Une queue durable par service **et par événement** : `payment.seat-reserved`, `booking.payment-completed`, etc.
- Dead-letter : exchange `ticket.dlx` et une `.dlq` par queue, avec bindings
- `Jackson2JsonMessageConverter`, messages persistants

```properties
spring.rabbitmq.listener.simple.retry.enabled=true
spring.rabbitmq.listener.simple.retry.max-attempts=3
spring.rabbitmq.listener.simple.default-requeue-rejected=false
```

### B6. Règles métier critiques

**Zéro survente** : mise à jour atomique dans booking-service.
```sql
UPDATE seat
SET status = 'HELD', booking_id = ?, hold_expires_at = ?
WHERE id = ? AND status = 'AVAILABLE';
-- 1 ligne modifiée : succès ; 0 ligne : répondre 409
```

**Cycle d'une place** : `AVAILABLE → HELD → SOLD`, ou retour à `AVAILABLE`.

- [ ] Expiration : tâche `@Scheduled` qui libère les places expirées et publie `SeatReleased`
- [ ] Paiement échoué : libérer la place (choix proposé)
- [ ] Prestataire sans réponse : timeout, état `PENDING`, puis vérification. Un timeout ne prouve pas l'échec
- [ ] Paiement réussi après expiration : ne pas attribuer la place, rembourser
- [ ] Double paiement : `bookingId` unique, utilisé comme clé d'idempotence
- [ ] Paiement demandé avant réception de `SeatReserved` : répondre 409, le client réessaie
- [ ] Idempotence : table `processed_event(event_id)` en clé primaire, écrite dans la même transaction que le traitement
- [ ] Publication après enregistrement (bonus : pattern *Outbox* pour ne perdre aucun événement)
- [ ] Traçabilité : journal de chaque étape d'achat (qui, quoi, quand)

### B7. Infrastructure de départ

```yaml
services:
  rabbitmq:
    image: rabbitmq:4-management
    ports: ["5672:5672", "15672:15672"]
  catalog-db:
    image: postgres:17
    environment: { POSTGRES_DB: catalog, POSTGRES_PASSWORD: dev }
    ports: ["5433:5432"]
  booking-db:
    image: postgres:17
    environment: { POSTGRES_DB: booking, POSTGRES_PASSWORD: dev }
    ports: ["5434:5432"]
  payment-db:
    image: postgres:17
    environment: { POSTGRES_DB: payment, POSTGRES_PASSWORD: dev }
    ports: ["5435:5432"]
```

- [ ] Ajouter les Dockerfiles et les services au compose pour que `docker compose up` lance tout

### B8. Ordre de développement
1. [ ] Contrat d'événements
2. [ ] docker-compose
3. [ ] booking-service (producteur)
4. [ ] payment-service (consommateur et producteur)
5. [ ] catalog-service
6. [ ] api-gateway
7. [ ] retry, DLQ, idempotence
8. [ ] notification-service (si le temps le permet)

### B9. Quatre scénarios à démontrer
1. [ ] **Nominal** : réserver, payer, vérifier `SOLD` et le catalogue mis à jour
2. [ ] **Panne** : arrêter payment-service, envoyer 5 réservations, voir les messages en attente, redémarrer
3. [ ] **Échec** : provoquer une erreur (par exemple montant négatif injecté), vérifier la DLQ après 3 tentatives
4. [ ] **Doublon** : republier le même `eventId`, un seul effet

Test conseillé en plus : 100 requêtes simultanées sur la même place, une seule réussit.

---

## Livrables

**Partie A**
- [ ] Dossier PDF de 12 à 15 pages : analyse, comparaison, décision, vue logique, vue physique
- [ ] Schémas lisibles, titrés, légendés, avec les mêmes noms dans les deux vues
- [ ] Soutenance : 10 min + 5 min de questions (l'enseignant défendra un autre style)

**Partie B**
- [ ] Dépôt Git : un dossier par service, plus la gateway
- [ ] README : lancement, ports, routes, exemples de requêtes
- [ ] Catalogue des événements, schéma RabbitMQ, lien avec la partie A
- [ ] Démonstration de 15 min en direct, depuis un démarrage à froid

## Calendrier
| Semaine | Travail | Rendu |
|---|---|---|
| 1 | Sujet, analyse | |
| 2 | Styles, matrice | |
| 3 | Décision, vues | **Dossier A et soutenance** |
| 4 | Événements, infrastructure, producteur | |
| 5 | Consommateur, gateway | **Point d'étape** |
| 6 | Résilience, documentation | |
| 7 | Démonstration | **Code B et démo** |