# Architecture Logicielle : synthèse du cours
Génie Informatique (Data Science & IA), 2ᵉ année. Enseignant : Fahmi Kallel

## Sommaire
- [0. Organisation de la matière](#0-organisation-de-la-matière)
- [Fil rouge ShopSmart](#fil-rouge--shopsmart)
- [1. Introduction à l'architecture](#1-introduction-à-larchitecture-logicielle)
- [1 bis. Architecture de déploiement](#1-bis-architecture-de-déploiement)
- [2. Qualité et conception](#2-qualité-logicielle-et-principes-de-conception)
- [3. Styles fondamentaux](#3-styles-architecturaux-fondamentaux)
- [4. Services, microservices, événements, IA](#4-services-microservices-événements-et-ia)
- [Fiche de révision](#fiche-de-révision)

---

## 0. Organisation de la matière

| Chapitre | Volume | Contenu |
|---|---|---|
| 1. Introduction | 4h | Vocabulaire, vues, UML |
| 2. Qualité et conception | 4h | Attributs de qualité, SOLID, refactoring |
| 3. Styles fondamentaux | 8h (2h cours, 6h TP) | Styles, couches, REST |
| 4. Architectures avancées | 8h (2h cours, 6h TP) | Services, microservices, événements |

**Objectifs :** analyser, concevoir, comparer, déployer.

**Évaluation**
- **Projet (70 %)**, en groupe : vues logique et physique, au moins 2 alternatives comparées, décisions argumentées, diagramme de déploiement, soutenance de 10 min + questions.
- **DS écrit (30 %)**, individuel, sans document, environ 1h30 : définitions, critique d'une architecture, diagramme UML (composants ou déploiement).

---

## Fil rouge : ShopSmart

Plateforme e-commerce avec recommandation IA. Objectif : réduire de **15 % en 6 mois** l'abandon de panier.

| # | Contrainte | Détail |
|---|---|---|
| C1 | Catalogue | Plus de 2 millions de produits, mis à jour en continu |
| C2 | Performance | Recommandations en moins de 200 ms (p95) |
| C3 | Pics de trafic | ×15 pendant les soldes |
| C4 | Fraîcheur du modèle | Réentraînement quotidien sans interruption |
| C5 | Cold start | Nouveaux clients et produits sans historique |
| C6 | RGPD | Aucune donnée personnelle accessible par un autre module |
| C7 | Budget | Maîtrisé, pas de surdimensionnement |
| C8 | Équipe | Réduite, 2 data scientists, pas de SRE |
| C9 | Mode dégradé | Le site marche même si l'IA tombe |
| C10 | Paiement | Prestataire tiers existant à conserver |

---

## 1. Introduction à l'architecture logicielle

### 1.1 Définition
L'architecture décrit les **structures** d'un système : ses **éléments**, leurs **relations** et leurs **propriétés**, ainsi que les principes qui guident son évolution. Ce sont les décisions **les plus difficiles et coûteuses à changer**.

**Rôle :** communication, fondation des qualités, référence commune, réduction du coût des évolutions.
**Principe :** plus une erreur structurelle est découverte tard, plus elle coûte cher.

### 1.2 Architecture, conception, code

| Niveau | Portée | Exemple |
|---|---|---|
| Architecture | Structure globale | Monolithe ou microservices ; format JSON entre tous les services |
| Conception | Intérieur d'un module | Patron Observer ; cache local à un composant |
| Code | Implémentation | Nom d'une variable ; `for` ou `while` |

### 1.3 Décisions et compromis
- **Décision architecturale :** choix structurant qui influence le système (monolithe ou distribué, synchrone ou asynchrone, une ou plusieurs bases, couches, API REST, déploiement).
- **Compromis (trade-off) :** gagner sur un attribut coûte souvent sur un autre. Exemple : un cache améliore la performance mais ajoute de l'invalidation et de la maintenance.
- **Piège :** « les microservices sont plus modernes, donc il faut les choisir ». Réponse : **cela dépend** des exigences, de la taille, de l'équipe, de la charge, du budget et de la complexité acceptable.
- **Rôle de l'architecte :** analyser, proposer, comparer, décider ou faciliter, documenter, communiquer, réévaluer.

### 1.4 Vocabulaire fondamental

| Notion | Définition |
|---|---|
| Composant | Unité de calcul et de données, encapsulée et remplaçable |
| Connecteur | Mécanisme d'interaction (appel, message, flux, événement), sans traitement métier ; synchrone ou asynchrone |
| Interface fournie | Ce que le composant offre |
| Interface requise | Ce dont il a besoin |
| Dépendance | A a besoin de B pour fonctionner ; les longues chaînes propagent les pannes |

Exemple : Commande appelle `encaisser()` de Paiement via REST.

### 1.5 Vues logique et physique
- **Vue logique :** organisation fonctionnelle (présentation, métier, données). Quoi et comment.
- **Vue physique :** machines et déploiement. Où.
- Elles évoluent indépendamment. Elles font partie du modèle **4+1 vues de Kruchten**.

**Mapping logique → physique**
- **Un vers un :** un composant sur un nœud dédié.
- **Plusieurs vers un :** plusieurs composants sur le même nœud.
- **Un vers plusieurs :** un composant répliqué sur plusieurs nœuds.

Trois composants logiques ne nécessitent **pas** forcément trois serveurs.

### 1.6 UML utilisé

| Diagramme | Montre |
|---|---|
| Composants | Composants et dépendances |
| Séquence | Ordre des interactions |
| Déploiement | Où s'exécutent les composants |

Dans un diagramme de composants, une flèche est une **dépendance réelle**, avec un coût de couplage.

### 1.7 Deux déploiements types

| Critère | A : petite startup (~1 000 utilisateurs) | B : grande plateforme (millions) |
|---|---|---|
| Nœuds | 1 serveur (web + app + BD) | Load balancer + 2 serveurs app + cache + BD répliquée |
| Coût et complexité | Faibles | Élevés |
| Disponibilité | SPOF (point unique de défaillance) | Bascule automatique |
| Scalabilité | Limitée | Horizontale |

---

## 1 bis. Architecture de déploiement

### Vocabulaire UML

| Terme | Sens |
|---|---|
| «device» | Matériel physique |
| «node» | Unité d'exécution physique ou virtuelle (VM, conteneur) |
| Server | Nœud spécialisé (web, application, BD) |
| «artifact» | Fichier ou processus déployé (.war, .jar, moteur de BD) |
| Connecteur | Communication nommée par son protocole (HTTPS, API REST, JDBC) |

```
Client --HTTPS--> Serveur web --API REST--> Serveur d'application --JDBC--> BD
```

### Les briques

| Brique | Rôle | Fonctionnement | Outils |
|---|---|---|---|
| Load balancer | Répartir les requêtes | Round-robin, moindre connexion, hachage IP ; retire les serveurs en panne | NGINX, HAProxy, AWS ALB/ELB, Traefik |
| Cache | Éviter de réinterroger la base | Lit le cache ; si *miss*, lit la base puis stocke | Redis, Memcached, ElastiCache |
| CDN | Servir le contenu statique près du visiteur | 1ʳᵉ requête vers l'origine, les suivantes depuis le point de présence | Cloudflare, CloudFront, Akamai, Fastly |
| Réplication BD | Copier les données en continu | Écritures sur le primaire, lectures sur les répliques | PostgreSQL, MySQL/MariaDB, MongoDB |

### Sept étapes pour distribuer une application
1. Serveurs **stateless** : l'état va dans Redis ou la base.
2. **Conteneuriser** : Docker, Podman.
3. **Orchestrer** (démarrer, remplacer, scaler) : Kubernetes, ECS/EKS, Nomad.
4. **Configuration et service discovery** : Consul, etcd.
5. **Répartir géographiquement** : multi-zone, multi-région.
6. **Observer** : Prometheus, Grafana, OpenTelemetry.
7. **Automatiser le déploiement** : GitHub Actions, GitLab CI, ArgoCD.

### Simulation du flux

| Indicateur | Trafic normal | Pic (soldes) |
|---|---|---|
| Requêtes/s | 120 | 3 200 |
| Serveurs actifs | 2/4 | 4/4 |
| Hit ratio du cache | 85 % | 90 % |
| Charge base primaire | 15 % | 54 % |

**Message clé :** la distribution n'est pas une cinquième brique, c'est la condition qui rend les quatre autres possibles.

---

## 2. Qualité logicielle et principes de conception

### 2.1 Exigences

| Critère | Fonctionnelle | Non fonctionnelle |
|---|---|---|
| Question | Quoi ? | Comment, combien ? |
| Vérification | Scénario | Mesure |
| Exemple | Passer une commande | Répondre en moins de 2 s |

Les exigences non fonctionnelles sont souvent oubliées jusqu'à ce qu'elles manquent.

**Formulations trompeuses**
- « Ajouter un moyen de paiement en moins d'un jour » : maintenabilité.
- « Refuser les mots de passe faibles » : fonctionnelle, motivée par la sécurité.
- « Afficher les ventes en temps réel » : mixte (fonction + performance).
- « Être auditable en moins d'une semaine » : maintenabilité, traçabilité.

### 2.2 Attributs de qualité
Une exigence non fonctionnelle rendue **mesurable**.

| Attribut | Définition | Exemple | Tension avec |
|---|---|---|---|
| Performance | Rapidité sous charge | 3 s → 300 ms avec cache | Maintenabilité |
| Scalabilité | Absorber la croissance | Black Friday | Coût |
| Disponibilité | Rester opérationnel | 99,99 % ≈ 52 min d'arrêt/an | Coût |
| Sécurité | Bloquer les accès non autorisés | Mots de passe jamais en clair | Performance |
| Maintenabilité | Comprendre, corriger, évoluer | Modifier 1 seul module | Performance |
| Coût | Construire, exploiter, évoluer | Dimensionnement adapté | Presque tous |

En IA : un modèle plus complexe améliore la pertinence mais augmente la latence.

### 2.3 Modularité et séparation des préoccupations
- **Modularité :** unités indépendantes. Permet le travail en parallèle, les tests isolés, le remplacement et la réutilisation.
- **Séparation des préoccupations :** une partie traite un seul aspect (présentation, métier, données).
- **Mauvais exemple :** une page qui mélange HTML, SQL, appel IA et calculs.
- **Découpage de ShopSmart :** Catalogue, Panier & Commande, Paiement, Recommandation, Pipeline d'entraînement, Feature Store.

### 2.4 Cohésion et couplage
- **Cohésion :** degré de lien entre les éléments d'un même module. On la veut **forte**.
- **Couplage :** dépendance envers les détails internes d'un autre module. On le veut **faible**.

| | Couplage faible | Couplage fort |
|---|---|---|
| **Cohésion forte** | L'objectif | Modules clairs mais trop dépendants |
| **Cohésion faible** | Indépendants mais mal définis | Le pire cas |

Les deux mesures sont **indépendantes** et s'appliquent à tous les niveaux (méthode, classe, module, système).

**God Class :** une classe qui fait tout. On la découpe en classes cohérentes communiquant par interfaces.

### 2.5 Principes de conception

| Principe | Idée |
|---|---|
| SRP | Une seule raison de changer |
| OCP | Ouvert à l'extension, fermé à la modification |
| DIP | Dépendre d'abstractions |
| DRY | Ne pas dupliquer la logique |
| KISS | Rester simple |
| YAGNI | Ne pas coder « au cas où » |

Ce sont des aides à la décision, pas des règles mécaniques.

### 2.6 Code smells

| Smell | Symptôme |
|---|---|
| God Class | Classe qui gère tout |
| Long Method | Méthode interminable |
| Duplicate Code | Logique copiée-collée |
| Feature Envy | Méthode qui utilise surtout les données d'une autre classe |
| Shotgun Surgery | Un changement oblige à modifier de nombreux modules |

### 2.7 Refactoring
Améliorer la structure **sans changer le comportement**, par petites étapes : identifier, modifier, vérifier.

| Technique | Effet |
|---|---|
| Extract Method | Isoler un bloc dans une méthode |
| Extract Class | Sortir une responsabilité |
| Rename | Clarifier un nom |
| Remove Duplication | Factoriser |
| Introduce Interface | Découpler |
| Replace Conditional with Polymorphism | Une classe par cas au lieu de `if/elif` |

**TP CommandeManager :** plus de 2000 lignes (commandes, paiements, facturation, emails) et accès direct au SQL des autres. Découpage attendu : au moins 4 modules, communiquant par interfaces, avec les données de paiement isolées.

---

## 3. Styles architecturaux fondamentaux

### 3.1 Style architectural
Modèle réutilisable qui fixe les règles d'organisation des composants. **Le style donne les règles, l'architecture est le plan.** Les technologies mettent en œuvre l'architecture, elles ne la sont pas.

### 3.2 Deux axes à ne pas confondre
- **Découpage et déploiement :** monolithe, monolithe modulaire, SOA, microservices.
- **Communication :** appel de méthode, API REST, messages/événements, pipeline.

**Les huit styles :** monolithe, couches/MVC, client-serveur/REST, monolithe modulaire, SOA, microservices, événementiel, pipeline et IA.

**Évolution de ShopSmart :** monolithe → couches → API REST → modules → services. Chaque étape répond à une limite observée.

### 3.3 Monolithe
Une seule unité construite et déployée, souvent avec une seule base. Monolithe ne veut pas dire désordonné.

| Atouts | Limites |
|---|---|
| Simple à développer et déployer | Compréhension difficile quand il grossit |
| Transactions faciles | Redéploiement complet |
| Peu coûteux, adapté à une petite équipe | On duplique tout pour monter en charge |
| Appels internes rapides | Technologie unique, couplage croissant |

Première limite : une même règle copiée (web, import CSV, mobile).

### 3.4 Couches
Chaque couche ne connaît que celle **immédiatement inférieure**, sans saut.

| Couche | Spring Boot | Responsabilité |
|---|---|---|
| Présentation | Controller | HTTP ↔ DTO, aucune règle métier |
| Métier | Service | Règles et transactions |
| Accès aux données | Repository | Lecture et écriture |
| Persistance | Entity (JPA/Hibernate) | Objet ↔ table |
| Base | MySQL | Stockage et contraintes |

Interdits : Controller → Repository, Repository → Controller, Service → Controller. On le vérifie dans les imports. Les entités et DTO sont des objets d'échange, pas des couches.

**Où placer une règle ?**

| Cas | Emplacement |
|---|---|
| Format d'email | Controller (validation du DTO) |
| Email déjà utilisé | Service + contrainte UNIQUE |
| Total, stock, compte bloqué | Service |
| Opération tout ou rien | Service (transaction) |
| Format d'affichage « 12,50 € » | Vue côté client |
| Pagination et tri | Controller + Repository |

**Limite :** toutes les requêtes traversent les couches ; une couche trop grosse devient un goulot.

### 3.5 N-tier
- **Couche :** organisation du code.
- **Tier :** lieu d'exécution.
- 1 tier (bureau), 2 tiers (client lourd + SGBD), 3 tiers (client, application, données).
- On ajoute un tier pour un besoin précis : proxy (sécurité, TLS, débit), cache (vitesse).

**Idées fausses :** 3 couches = 3 tiers ; 3 tiers = microservices ; il faut des machines distinctes ; plus de tiers = meilleur.

### 3.6 MVC
- **Modèle :** données et règles.
- **Vue :** affichage (HTML ou JSON).
- **Contrôleur :** reçoit la requête, appelle le modèle, choisit la vue.

MVC est un patron de **présentation**, pas un style d'application complet. `@Controller` renvoie une vue HTML ; `@RestController` renvoie du JSON.

### 3.7 Architecture à base de composants
Unités autonomes avec **interfaces fournies et requises**, encapsulation et remplaçabilité. En Spring : interface + bean + **injection de dépendances** (on peut tester avec un faux composant).

| Notion | Question | Déployé à part ? |
|---|---|---|
| Couche | Quel rôle technique ? | Non |
| Composant | Quelle unité remplaçable ? | Non |
| Module | Quel domaine métier ? | Non |
| Service | Quelle unité appelée par le réseau ? | Oui |

### 3.8 Client-serveur et REST
**Client-serveur :** le client demande, le serveur détient les règles et les données.

**REST** est un style, pas une librairie. Six contraintes :
1. Client-serveur
2. Sans état
3. Cacheable
4. Interface uniforme
5. Système en couches
6. Code à la demande (facultatif)

**URI :** des noms au pluriel, sans verbe (`/api/produits/12`, `/api/commandes/7/statut`).

| Méthode | Sens | Succès | Sûre | Idempotente |
|---|---|---|---|---|
| GET | Lire | 200 | Oui | Oui |
| POST | Créer | 201 | Non | Non |
| PUT | Remplacer | 200 | Non | Oui |
| PATCH | Modifier en partie | 200 | Non | Pas garanti |
| DELETE | Supprimer | 204 | Non | Oui |

Contre les doublons de POST : **Idempotency-Key**.

| Code | Sens |
|---|---|
| 200 / 201 / 204 | OK / créé / sans contenu |
| 400 | Requête invalide |
| 401 / 403 | Non authentifié / interdit |
| 404 | Introuvable |
| 409 | Conflit |
| 422 | Non traitable (stock insuffisant) |
| 429 | Trop de requêtes |
| 500 | Erreur serveur (sans trace technique) |

- **Sans état :** token dans chaque requête, serveurs interchangeables. Les données restent en base.
- **Cache :** `Cache-Control`, `ETag`, `If-None-Match`, réponse **304**. Données personnelles : `private` ou `no-store`.
- **Versioning :** URI, en-tête, type de média ou paramètre. Nouvelle version seulement si le changement est cassant. En-têtes `Deprecation` et `Sunset`. Une seule logique métier.
- **Pagination :** `page`, `size`, `sort`, taille maximale, filtre et tri côté base.
- **Erreurs :** format unique `application/problem+json` (RFC 9457, `ProblemDetail`).
- **Richardson :** 0 (un seul endpoint), 1 (ressources), 2 (verbes et statuts), 3 (HATEOAS). Le niveau 2 est le standard.

**Checklist REST :** URI nominales ; bons verbes ; bons statuts ; pas de session ; DTO et non entités ; listes paginées ; erreurs uniformes ; contrat versionné et documenté.

### 3.9 Technologies du TP

| Outil | Rôle |
|---|---|
| Spring | Conteneur et injection de dépendances |
| Spring Boot | Démarrage et configuration |
| Spring MVC | Requêtes HTTP |
| Spring Data JPA | Repositories générés |
| JPA | Spécification de persistance |
| Hibernate | Implémentation de JPA |
| JDBC | Accès à la base |

**Annotations :** `@RestController`, `@RequestMapping`, `@GetMapping`… (présentation) ; `@Service` (métier) ; `@Repository` (données) ; `@Entity`, `@Id`, `@OneToMany`, `@ManyToOne` (persistance) ; `@Valid`, `@NotBlank`, `@Email` (validation) ; `@RestControllerAdvice`, `@ExceptionHandler` (erreurs).

**Environnement :** JDK 21, Eclipse + Spring Tools 4, Maven 3.9, MySQL 8.4, Node.js 22.

**10 étapes :** projet, configuration MySQL/JPA, Client (entité et repository), CRUD Client, Produit, Commande, DTO/validation/exceptions, Swagger, React, analyse de la transformation.

**Bilan :** React + API = client-serveur ; séparation front/back ≠ microservices. La migration change la frontière (HTTP/JSON, contrat, CORS, erreurs réseau), pas le domaine ni la base.

### 3.10 Monolithe modulaire
**Module :** un domaine métier, des détails cachés, une interface publique.
Les couches découpent **horizontalement**, les modules **verticalement** ; un bon monolithe combine les deux.

**Quatre règles**
1. Un sujet métier par module.
2. Une interface publique petite et stable.
3. Aucun accès au Repository ou aux tables d'un autre (stocker `produitId`, pas `@ManyToOne` vers Produit).
4. Dépendances dans un seul sens, vérifiées par **ArchUnit**.

**Avantages :** un seul déploiement, changements locaux, tests isolés, extraction future facilitée.

---

## 4. Services, microservices, événements et IA

### 4.1 Limites d'un seul déploiement
Tout dupliquer lors des pics, redéployer tout le `.jar`, lier le cycle du modèle IA à celui de l'application, coordonner les équipes.

### 4.2 Service et principes
**Service :** unité autonome offrant une capacité métier par un **contrat** (OpenAPI, WSDL, schéma), accessible par le réseau.

**Huit principes :** contrat explicite, couplage faible, abstraction, autonomie, réutilisabilité, composabilité, sans état, découvrabilité.

**Granularité :** monolithe → service-based (4 à 12 gros services, base souvent commune) → SOA → microservices.

### 4.3 SOA
Services d'entreprise réutilisables, contrats (souvent WSDL/SOAP), **ESB**, gouvernance centrale. Utile pour relier des systèmes existants hétérogènes.

**L'ESB** route, traduit (ex. JSON → XML), orchestre, trace et sécurise.
- Sans bus : 5 applications = jusqu'à 10 connexions (10 applications = 45).
- Avec bus : une connexion par application.
- Risque : goulot et point fragile.

### 4.4 Microservices
Petits services par capacité métier, **déployables et scalables séparément**, en général avec **une base chacun**, derrière une **API Gateway**. Héritiers de SOA, rendus possibles par Docker, Kubernetes, l'intégration continue, REST et la messagerie.

**Coût du réseau :** timeouts, nouvelles tentatives, **circuit breaker**, mode dégradé, cohérence sans transaction unique, supervision.

**ShopSmart :** Catalogue, Panier/Commande, Paiement, Recommandation IA, Notifications.

### 4.5 Évolution historique

| Architecture | Limite |
|---|---|
| 2 tiers | Logique dupliquée sur chaque poste |
| 3 tiers / n-tier | Back-end de plus en plus gros |
| SOA | Bus lourd, services trop gros |
| Microservices | Complexité distribuée |

### 4.6 Comparaisons

| Critère | Monolithe en couches | Monolithe modulaire | SOA | Microservices |
|---|---|---|---|---|
| Déploiement | 1 | 1 | Services + bus | 1 par service |
| Découpage | Technique | Domaine | Gros services | Petites capacités |
| Base | 1 | 1 (tables par module) | Souvent partagée | 1 par service |
| Communication | Méthodes | Interfaces Java | ESB, SOAP/XML | REST, messages |
| Gouvernance | 1 équipe | 1 équipe | Centralisée | Décentralisée |
| Montée en charge | Globale | Globale | Par service | Par service |
| Exploitation | Simple | Simple | Lourde | Très complexe |
| Risque | Code spaghetti | Discipline non tenue | Bus goulot | Complexité distribuée |

### 4.7 Communication

| Option | Usage |
|---|---|
| REST | API publiques, front ↔ back |
| SOAP | Intégration d'entreprise formelle |
| gRPC (Protobuf) | Appels internes rapides |
| Messages / événements | Asynchrone, forte charge, découplage |

**Synchrone :** simple, mais A dépend de B. **Asynchrone :** résilient, mais plus difficile à suivre.
REST est un mode de communication utilisable dans plusieurs styles.

### 4.8 Quand découper ?
- **Découper :** équipes bloquées, charges très différentes, déploiements indépendants fréquents, technologie différente nécessaire.
- **Rester :** petite équipe, budget serré, pas d'automatisation ni de supervision, domaine instable, aucun problème mesuré.

On migre pour un **problème observé**, jamais par anticipation.

### 4.9 Architecture événementielle
Des producteurs publient des événements dans un **broker** ; les consommateurs réagissent. Le producteur ignore qui écoute.
Exemple : `commande_validee` → Notifications, Facturation, Stock, Réentraînement IA.
**Compromis :** découplage contre traçabilité, cohérence différée et complexité.

### 4.10 Pipeline (filtres)
Étapes indépendantes et enchaînées, testables et remplaçables.
Exemple : achats bruts → nettoyage → variables → entraînement → modèle.

### 4.11 Architectures IA
- **Entraînement (offline) :** historique → features → entraînement → **registre de modèles**.
- **Inférence (online) :** requête → **model-serving** → dernier modèle validé → réponse.
- Les deux chemins sont séparés pour ne pas dégrader le service.
- **Model-serving** (ex. FastAPI) : valide l'entrée, garde le modèle en mémoire, prédit, journalise. Il n'entraîne jamais.
- **Mode dégradé :** règles simples si le modèle est indisponible ou lent.
- **Model drift :** la qualité baisse sans erreur visible (200 OK). Il faut journaliser et surveiller.

### 4.12 Choisir un style

| Question | Orientation |
|---|---|
| Combien de développeurs ? | 1–5 monolithe ; 6–20 modulaire ; plus de 20 services |
| Domaine stable ? | Flou : monolithe ; compris : découpage possible |
| Déploiement ou charge séparés ? | Si oui : services |
| Maturité DevOps ? | Débutante : monolithe ; solide : microservices possibles |
| Systèmes existants à relier ? | Si nombreux : SOA |

**ShopSmart aujourd'hui :** monolithe, puis monolithe modulaire.

---

## Fiche de révision

- Architecture = décisions structurelles difficiles à changer.
- Tout choix a un compromis ; la réponse dépend du contexte.
- Logique = quoi/comment ; physique = où.
- Couche ≠ tier ≠ composant ≠ module ≠ service.
- Forte cohésion, couplage faible.
- Une règle métier s'écrit une fois, dans le Service.
- Front séparé + back unique ≠ microservices.
- REST : ressources, verbes, codes, sans état.
- Modulariser avant de distribuer.
- En IA : séparer entraînement et inférence, prévoir un mode dégradé, surveiller la dérive.