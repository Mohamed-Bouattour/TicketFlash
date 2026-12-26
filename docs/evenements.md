# Catalogue des événements et topologie RabbitMQ

## Enveloppe commune

```json
{
  "eventId": "7f3c9a1e-5b0d-4c39-9d43-0c1f6f0f2a11",
  "type": "SeatReserved",
  "version": 1,
  "occurredAt": "2026-12-26T14:30:00Z",
  "payload": { }
}
```

- `eventId` identifie **le message**. C'est lui qui permet de repérer un doublon.
- Le spectacle s'appelle toujours `showId`.
- `seatVersion` augmente de 1 à chaque changement d'une place. catalog-service ignore une version plus ancienne que la sienne.
- Chaque service a sa propre copie des classes d'événements : aucune classe partagée.

## Les six événements

| Événement | Routing key | Producteur | Consommateurs | Contenu (`payload`) |
|---|---|---|---|---|
| ShowPublished | `show.published` | catalog | booking | showId, price, seatIds |
| SeatReserved | `seat.reserved` | booking | payment, catalog | bookingId, showId, seatId, seatVersion, userId, amount, expiresAt |
| SeatReleased | `seat.released` | booking | catalog, payment | bookingId, showId, seatId, seatVersion, reason |
| SeatSold | `seat.sold` | booking | catalog, notification | bookingId, showId, seatId, seatVersion, userId |
| PaymentCompleted | `payment.completed` | payment | booking | bookingId, amount |
| PaymentFailed | `payment.failed` | payment | booking | bookingId, reason |

`reason` de SeatReleased vaut `EXPIRED` ou `PAYMENT_FAILED`.

**PaymentCompleted ne veut pas dire « vendu »** : seul SeatSold le dit.

## Topologie

![Topologie RabbitMQ](uml/rabbitmq.svg)

| Élément | Choix |
|---|---|
| Exchange | `ticket.events`, type topic, durable |
| Queues | une par service **et** par événement, durables |
| Dead-letter exchange | `ticket.dlx`, type direct |
| Dead-letter queues | `<nom de la queue>.dlq`, une par queue |
| Messages | JSON, persistants |
| Tentatives | 3 au total (attentes de 1 s), puis dead-letter queue |

Chaque service déclare ses propres queues au démarrage (`RabbitConfig.java`).
La gateway démarre en dernier : toutes les queues existent avant la première requête.
La queue de notification-service n'existe qu'après son premier démarrage : les ventes précédentes ne sont pas notifiées.

## Aucun événement perdu : l'Outbox

1. Le service écrit la donnée métier **et** l'événement (table `outbox_event`) dans la même transaction.
2. `OutboxRelay` lit les lignes non envoyées toutes les 300 ms et les publie.
3. La ligne est marquée envoyée seulement après la confirmation de RabbitMQ.

Si le service plante entre les étapes 2 et 3, le message part deux fois. C'est voulu : mieux vaut un doublon qu'une perte.

## Aucun double effet : l'idempotence

Le consommateur insère `eventId` dans `processed_event` (clé primaire) **dans la même transaction** que son traitement.
Si l'insertion ne fait rien, l'événement est déjà traité et on s'arrête. Si le traitement échoue, l'insertion est annulée aussi, donc le message peut être retenté.
