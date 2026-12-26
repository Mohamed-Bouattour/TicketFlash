# Préparer la soutenance

## Le projet en 30 secondes

> TicketFlash vend des places de concert. Tout le monde arrive à la même minute et veut les mêmes places. Nous avons séparé trois métiers qui n'ont pas la même charge : **consulter**, **réserver**, **payer**. Un seul service décide de l'état d'une place, avec une seule requête SQL : c'est ce qui rend la survente impossible. Les services se parlent par messages : si le paiement tombe, on peut toujours consulter et réserver.

## Chaque choix, expliqué simplement

| Choix | Pourquoi | Ce que ça coûte |
|---|---|---|
| **Microservices** | Le catalogue reçoit beaucoup plus de trafic que la vente, et doit survivre à ses pannes | Plus de conteneurs, cohérence à terme |
| **booking seul maître des places** | Une règle critique = un seul endroit | Le catalogue affiche une copie, parfois en retard d'un instant |
| **UPDATE conditionnel** | La base choisit un seul gagnant ; pas de verrou à gérer nous-mêmes | Les perdants reçoivent un 409 |
| **RabbitMQ** | L'émetteur n'attend pas le récepteur. Service arrêté : les messages attendent | Doublons et désordre à gérer |
| **Outbox** | Enregistrer en base et publier sont deux actions. Un plantage entre les deux perdrait l'événement. On écrit donc l'événement en base, puis on l'envoie | Une table et une tâche de plus |
| **processed_event** | Un message peut arriver deux fois. La clé primaire refuse le deuxième | Une écriture de plus par message |
| **seatVersion** | Un vieux message ne doit pas écraser un état plus récent | Un numéro à transporter |
| **202 pour le paiement** | Le prestataire met jusqu'à 8 s : on ne fait pas attendre le client | Le client doit revenir lire le résultat |
| **État PENDING** | Un timeout veut dire « je ne sais pas », pas « refusé » | Il faut vérifier plus tard |
| **Circuit breaker** | Après 5 échecs sur 10 appels, on laisse le prestataire tranquille 10 s | Des paiements attendent un peu plus |
| **Dead-letter queue** | Un message impossible à traiter ne doit pas bloquer les autres | Quelqu'un doit la surveiller |
| **Gateway** | Un seul endroit pour l'identité et la limite de débit | Composant partagé : à redonder |
| **Redis** | Toutes les instances de la gateway partagent les mêmes compteurs | Un composant de plus |
| **MySQL, une base par service** | Personne ne modifie les données d'un autre | Pas de jointure ni de transaction entre services |

## Les fichiers importants

À savoir ouvrir et expliquer. Chemins raccourcis, sous `src/main/java/com/ticketflash/...`.

| Fichier | À retenir |
|---|---|
| `booking-service` · `repository/SeatRepository.java` | **Le plus important.** Les trois UPDATE : `hold`, `sell`, `release` |
| `booking-service` · `service/BookingService.java` | Les règles : réserver, vendre, libérer, paiement trop tard |
| `booking-service` · `service/ExpirationJob.java` | Libère les places expirées, chaque seconde |
| `booking-service` · `outbox/Outbox.java` et `OutboxRelay.java` | Écrire l'événement, puis l'envoyer |
| `booking-service` · `repository/ProcessedEventRepository.java` | Bloquer les doublons |
| `booking-service` · `config/RabbitConfig.java` | Exchange, queues, dead-letter queues |
| `payment-service` · `service/PaymentService.java` | Les états d'un paiement et le remboursement |
| `payment-service` · `service/PaymentWorker.java` | Appels au prestataire en arrière-plan |
| `payment-service` · `provider/ProviderClient.java` | Timeout de 10 s et circuit breaker |
| `catalog-service` · `repository/SeatRepository.java` | `updateIfNewer` : ignorer un message en retard |
| `api-gateway` · `application.yml` | Routes et limites de débit |
| `api-gateway` · `UserHeaderFilter.java` | Efface le `X-User-Id` du client, met celui du JWT |
| `docker-compose.yml` | Ordre de démarrage et contrôles de santé |
| `booking-service` · `ConcurrentReservationTest.java` (tests) | 100 clients, une place, un gagnant |

## La démonstration (15 minutes)

**La veille :** lancer `docker compose build` et vérifier les 4 scripts. Le jour J, la compilation sera déjà faite.
**Avant de commencer :** fermer Chrome (sauf un onglet), Discord et Steam. Prévoir deux fenêtres : PowerShell et la console RabbitMQ (http://localhost:15672).

| Temps | Action | À dire |
|---|---|---|
| 0–2 min | `docker compose down`, puis `docker compose up -d --wait` | « Démarrage à froid : la gateway attend que tout soit prêt » |
| 2–5 min | `scripts\1-nominal.ps1` | « Bob reçoit 409. La place devient SOLD seulement après SeatSold » |
| 5–8 min | `scripts\2-panne.ps1`, console sur l'onglet Queues | « Paiement arrêté : on réserve encore, 5 messages attendent » |
| 8–10 min | `scripts\3-echec.ps1` | « Montant négatif : 3 essais, puis la dead-letter queue » |
| 10–12 min | `scripts\4-doublon.ps1` | « Même eventId, un seul effet » |
| 12–14 min | `scripts\5-bonus-foule-et-robot.ps1` | « 100 clients, 1 succès, 99 refus. Et le robot reçoit 429 » |
| 14–15 min | Ouvrir `SeatRepository.java` | « Voici la ligne qui garantit zéro survente » |

**Si un script échoue :** `docker compose ps`, puis `docker compose logs --tail 50 <service>`. Expliquer le diagnostic vaut mieux que cacher l'erreur.

## 20 questions probables

**1. Pourquoi des microservices, alors que vous n'êtes que trois ?**
À cause de trois contraintes : le pic C1 ne touche que la lecture, le paiement C4 est lent, et le catalogue C5 doit survivre. Notre matrice reconnaît le prix : 1 en délai, en coût et en compétences. Sans ces contraintes, nous prendrions le monolithe modulaire.

**2. Un monolithe modulaire dupliqué dix fois ne suffirait-il pas ?**
Il tiendrait peut-être la charge, mais on dupliquerait aussi le paiement. Et ses appels de 8 s occuperaient les mêmes threads que la consultation. On peut réduire ce risque avec des pools séparés ; les microservices l'isolent complètement.

**3. Votre matrice n'est-elle pas faite pour gagner ?**
Nous avons testé sa solidité. Si scalabilité et disponibilité passent à un poids de 3, c'est l'égalité (47 partout). À 2, les monolithes gagnent (45 contre 41). Le choix dépend donc de C1, C4 et C5, et nous le disons.

**4. Comment garantissez-vous zéro survente ?**
`UPDATE seat SET status='HELD' WHERE id=? AND status='AVAILABLE'`. MySQL verrouille la ligne : les requêtes passent l'une après l'autre. La première modifie 1 ligne, les suivantes 0. Zéro ligne donne un 409.

**5. Et avec plusieurs instances de booking-service ?**
Rien ne change : le verrou est dans la base, pas dans la mémoire Java. C'est pour cela que nous n'utilisons pas `synchronized`.

**6. Pourquoi pas un SELECT puis un UPDATE ?**
Entre les deux, un autre client peut prendre la place. Avec un seul UPDATE conditionnel, vérifier et modifier sont une seule action.

**7. Que se passe-t-il si le paiement réussit après les 10 minutes ?**
booking ne vend pas, car `sell` exige que la place soit encore bloquée et non expirée. Il publie SeatReleased. payment voit « encaissé et libéré » et rembourse.

**8. Et si SeatReleased arrive avant PaymentCompleted ou même avant SeatReserved ?**
payment garde une seule ligne par réservation, avec un indicateur `released`. Quel que soit l'ordre, la règle est la même : libérée et encaissée, donc remboursée.

**9. Pourquoi un timeout n'est-il pas un échec ?**
Le prestataire a pu prendre l'argent sans avoir eu le temps de répondre. On reste en PENDING, puis on lui demande l'état avec la même clé, `bookingId`. Cette clé empêche un double débit.

**10. À quoi sert le circuit breaker si vous avez déjà un timeout ?**
Le timeout limite un appel. Le circuit breaker évite de répéter des appels inutiles quand le prestataire est en panne. Après 10 s, il laisse passer 2 appels d'essai ; s'ils réussissent, le trafic reprend.

**11. À quoi sert l'Outbox ?**
On ne peut pas enregistrer en base et publier dans RabbitMQ en une seule transaction. Si le service plante entre les deux, l'événement est perdu. Avec l'Outbox, l'événement est enregistré dans la même transaction que la donnée, puis envoyé jusqu'à confirmation.

**12. L'Outbox garantit-elle « exactement une fois » ?**
Non, « au moins une fois ». Un doublon est possible, d'où `processed_event` chez les consommateurs. Les deux ensemble donnent un seul effet.

**13. Pourquoi écrire `processed_event` dans la même transaction que le traitement ?**
Si on l'écrivait avant et que le traitement échouait, le message serait ignoré au prochain essai, donc perdu. Si on l'écrivait après, un plantage entre les deux ferait traiter le message deux fois.

**14. Que devient un message en dead-letter queue ?**
Il attend une décision humaine. On le lit dans la console, on corrige la cause, puis on le republie ou on le supprime. Il manque une alerte automatique : c'est prévu dans le dossier, pas dans le code.

**15. Pourquoi le catalogue n'écoute-t-il pas PaymentCompleted ?**
Parce que « payé » ne veut pas dire « vendu ». Si le paiement arrive trop tard, la place n'est pas vendue. Seul SeatSold, publié par booking, est fiable.

**16. Un client peut-il voir une place libre qui est déjà prise ?**
Oui, pendant un court instant : c'est la cohérence à terme. Il recevra un 409 en essayant de réserver. L'affichage peut être en retard, la vente jamais fausse.

**17. Comment bloquez-vous les robots ?**
Limite de débit à la gateway : 5 requêtes par seconde et par client pour réserver, rafale de 10, puis 429. Un robot avec mille comptes passerait encore : il faudrait un CAPTCHA et une file d'attente virtuelle, prévus dans le dossier mais non développés.

**18. Que se passe-t-il si quelqu'un envoie un faux `X-User-Id` ?**
La gateway l'efface toujours et met l'identité du JWT vérifié. Un test le prouve. En revanche, un accès direct au port 8082 contournerait la gateway : en production, ces ports sont fermés.

**19. Avez-vous testé 100 000 connexions ?**
Non. Nous avons testé 100 réservations simultanées de la même place. Le dimensionnement est un calcul avec des hypothèses écrites, à remplacer par un vrai test de charge.

**20. Que feriez-vous avec deux semaines de plus ?**
Un test de charge, une alerte sur les dead-letter queues, la purge des tables techniques, puis un serveur d'identité. Et nous mesurerions avant d'ajouter des instances.

## Pièges à éviter à l'oral

- Ne dites pas « les microservices sont plus modernes ». Dites quelle contrainte les impose.
- Ne dites pas « ça tient 100 000 connexions ». Dites « nous l'avons calculé, pas mesuré ».
- Ne confondez pas **SeatReserved** (bloquée), **PaymentCompleted** (encaissé) et **SeatSold** (vendue).
- Le cahier donne l'exemple `shop.events` : chez nous l'exchange s'appelle `ticket.events`.
