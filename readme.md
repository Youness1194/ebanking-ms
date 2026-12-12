## Rapport de projet — Application de Digital Banking Micro-Services
### Extension : demandes de crédit, Keycloak, Kafka, MCP et Discord

**Module :** Systèmes distribués et Architectures Orientées Micro Services  
**Année universitaire :** 2025–2026  
**Étudiant :** HATTABI Youness

---

## Table des matières

1. [Introduction](#1-introduction)
2. [Architecture globale](#2-architecture-globale)
3. [Technologies utilisées](#3-technologies-utilisées)
4. [Backend — Spring Boot et Spring Cloud](#4-backend--spring-boot-et-spring-cloud)
5. [Frontend — Angular](#5-frontend--angular)
6. [Chatbot — Spring AI, Ollama et Discord](#6-chatbot--spring-ai-ollama-et-discord)
7. [Sécurité avec Keycloak](#7-sécurité-avec-keycloak)
8. [Extension crédit](#8-extension-crédit)
9. [Diagrammes de conception](#9-diagrammes-de-conception)
10. [Installation et exécution locale](#10-installation-et-exécution-locale)
11. [Démonstration et scénarios à tester](#11-démonstration-et-scénarios-à-tester)
12. [Tests et validation](#12-tests-et-validation)
13. [Limites et perspectives](#13-limites-et-perspectives)
14. [Conclusion](#14-conclusion)

---

## 1. Introduction

Ce projet consiste en la conception et la réalisation d'une **plateforme de digital banking**, couvrant la gestion des clients, la gestion des comptes courants et des comptes épargne, les mouvements financiers et la consultation de l'historique des opérations.

La première version reposait sur un backend Spring Boot monolithique, un frontend Angular et un chatbot utilisant OpenAI, une approche RAG et Telegram. La deuxième version est une **refonte vers une architecture microservices**, réalisée en conservant le domaine fonctionnel initial et en réutilisant l'interface Angular.

La version présentée ici ajoute le **travail complémentaire du Projet E-Bank — Suite** : un parcours sécurisé de **demande de crédit**, du dépôt par le client à la décision du conseiller.

| Exigence de l'énoncé | Réalisation |
| --- | --- |
| Microservice de demandes de crédit | `credit-service` (port 8085, base `credit_db`), exposé par la Gateway |
| Dépôt depuis Angular | Formulaire « Credit requests » du client (section 8.1) |
| Dépôt depuis le chatbot via MCP | Bot Discord, outils MCP de `credit-service` (section 8.6) |
| Tableau de bord conseiller | Compteurs, délai moyen et filtre de période (section 8.3) |
| Événements Kafka | Topic `credit-events`, clé = référence (section 8.4) |
| Microservice de notifications | `notification-service`, consommateur idempotent (section 8.5) |
| Sécurité Keycloak | OpenID Connect côté Angular, OAuth 2.0 côté services (section 7) |
| Extension choisie | **Suivi des demandes via le chatbot** : outil MCP `get_my_requests`, commande `/status` (section 8.7) |

> **Adaptation à l'énoncé.** L'énoncé cite Telegram. Le projet disposait déjà d'un bot **Discord** configuré dans `chat-service` ; le chatbot de dépôt utilise donc Discord. Le mécanisme est le même (association du compte à l'identité E-Bank depuis Angular, confirmation explicite, appel d'un outil MCP) et ne dépend pas de la plateforme de messagerie.

---

## 2. Architecture globale

### 2.1 Vue d'ensemble

![Architecture de l'extension crédit](resources/architecture_suite.png)
Il montre:


1. **Dépôt web.** Angular authentifie l'utilisateur auprès de **Keycloak** (OpenID Connect, PKCE) puis appelle `credit-service` à travers la **Gateway** avec le jeton obtenu.
2. **Dépôt Discord.** Le client associe son compte Discord à son identité E-Bank avec un code obtenu dans Angular. La commande `/credit` affiche un récapitulatif ; après confirmation, `chat-service` appelle l'outil **MCP** `submit_credit_request` de `credit-service`, avec le jeton du client technique `ebanking-bot` (rôle `BOT`).
3. **Événements.** Après l'enregistrement en base, `credit-service` publie `SUBMITTED` puis `DECIDED` sur **Kafka**. `notification-service` consomme `DECIDED` et enregistre une notification que le client consulte dans Angular.

Les deux canaux appellent la même méthode de `credit-service` : la validation, la référence et les événements sont identiques.

### 2.2 Services et ports

| Composant | Port local | Responsabilité |
| --- | ---: | --- |
| **Discovery Service** | `8761` | Registre Eureka et découverte des instances |
| **Config Service** | `9999` | Configuration externalisée, via dépôt `config-repo` en mode natif |
| **Gateway Service** | `8888` | Routage dynamique, jeton exigé à l'entrée, Swagger centralisé |
| **Customer Service** | `8081` | CRUD clients, recherche et contrôle d'accès aux profils |
| **Account Service** | `8082` | Comptes, opérations financières, historique, contrôles de solde |
| **Chat Service** | `8083` | API conversationnelle, Spring AI, Ollama, bot Discord, client MCP |
| **Credit Service** | `8085` | Demandes de crédit, décisions, statistiques, serveur MCP, producteur Kafka |
| **Notification Service** | `8086` | Consommateur Kafka, notifications des clients |
| **Keycloak** | `8180` | Authentification OpenID Connect, rôles, émission des jetons |
| **Kafka** | `9092` | Bus d'événements (topic `credit-events`) |
| **Angular** | `4200` | Interface web client, conseiller et administrateur |
| **Ollama** | `11434` | Exécution locale du modèle de langage |
| **MySQL** | `3306` | Bases indépendantes des services métier |

`auth-service` (port 8084) a été **retiré du parcours** : Keycloak émet désormais les jetons. Son code reste dans le dépôt à titre d'historique, mais la Gateway ne le route plus et il n'est plus démarré.

### 2.3 Communication interservices

- **REST / JSON** pour les interfaces Angular ↔ Gateway ↔ services.
- **Eureka + LoadBalancer** pour les routes `lb://...` et la résolution des services.
- **OpenFeign** pour la vérification de l'existence d'un client lors de la création d'un compte.
- **JWT relay** pour transmettre l'identité authentifiée à Customer Service lors de cet appel synchrone.
- **Resilience4j** pour éviter des appels répétés à Customer Service lors d'une indisponibilité.
- **Kafka (asynchrone)** entre `credit-service` et `notification-service` : aucun appel direct, seul le topic `credit-events` les relie.
- **MCP (HTTP streamable)** entre `chat-service` (client) et `credit-service` (serveur), sur le chemin `/mcp`, **non routé par la Gateway** : seul le jeton `BOT` y est accepté.
- **Appel Java interne** entre le listener Discord et `ChatService` pour la commande `/ask`.

### 2.4 Organisation des données

```text
MySQL
├── customer_db      -> clients
├── account_db       -> comptes et opérations
├── credit_db        -> demandes de crédit, liens Discord
└── notification_db  -> notifications
```

Les identifiants `customerId` établissent des associations entre les domaines. Il n'existe **pas de relation JPA directe entre des entités appartenant à deux microservices différents**. L'ancienne base `auth_db` n'est plus utilisée : les utilisateurs sont dans Keycloak.

---

## 3. Technologies utilisées

| Domaine                   | Technologies                                              | Rôle                                                      |
| ------------------------- | --------------------------------------------------------- | --------------------------------------------------------- |
| Langage backend           | Java 21                                                   | Développement des services                                |
| Framework backend         | Spring Boot 4.1.1                                         | Conteneur et infrastructure applicative                   |
| Infrastructure distribuée | Spring Cloud 2025.1.3                                     | Configuration, découverte, routage et communication       |
| Découverte                | Netflix Eureka                                            | Enregistrement et localisation des services               |
| Configuration             | Spring Cloud Config Server                                | Centralisation des fichiers `.properties`                 |
| Routage                   | Spring Cloud Gateway WebFlux                              | Entrée REST centralisée                                   |
| Communication             | OpenFeign, Spring Cloud LoadBalancer                      | Appels synchrones entre services                          |
| Persistance               | Spring Data JPA, Hibernate, MySQL                         | Stockage relationnel                                      |
| DTO et mapping            | Java Records, MapStruct, Lombok                           | Contrats et réduction du code répétitif                   |
| Identité                  | Keycloak 26.7, OpenID Connect, PKCE                       | Authentification des utilisateurs et du bot, rôles        |
| Sécurité                  | Spring Security, OAuth2 Resource Server, JWT RS256 / JWKS | Autorisation et vérification distribuée des jetons        |
| Événements                | Apache Kafka 4.1 (`apache/kafka`), `spring-boot-starter-kafka` | Publication et consommation des événements de crédit  |
| MCP                       | Spring AI MCP (serveur `credit-service`, client `chat-service`) | Outils appelés par le chatbot                        |
| Infrastructure locale     | Docker Compose                                            | MySQL, Kafka et Keycloak                                  |
| Résilience                | Resilience4j, Spring Cloud CircuitBreaker                 | Tolérance aux défaillances                                |
| Documentation API         | Springdoc OpenAPI 3.1.1, Swagger UI                       | Exploration et test des APIs                              |
| Frontend                  | Angular 21, TypeScript, Bootstrap, `keycloak-js`          | Interface utilisateur et connexion Keycloak               |
| Réactivité frontend       | Angular Signals, RxJS, Reactive Forms                     | État de l'interface et communication HTTP                 |
| Intelligence artificielle | Spring AI 2.0.1, Ollama, `qwen2.5:1.5b`                   | Génération locale de réponses                             |
| Discord                   | JDA 6.3.1                                                 | Bot et interactions slash commands                        |
| Build et outillage        | Maven, npm, Git, GitHub                                   | Compilation, exécution et versionnement                   |

---

## 4. Backend — Spring Boot et Spring Cloud

### 4.1 Structure générale du dépôt

```text
ebanking-ms/
├── discovery-service/
├── config-service/
├── gateway-service/
├── customer-service/
├── account-service/
├── credit-service/          # demandes de crédit, MCP, producteur Kafka
├── notification-service/    # consommateur Kafka
├── chat-service/            # Spring AI, Discord, client MCP
├── auth-service/            # retiré du parcours (remplacé par Keycloak)
├── config-repo/             # un fichier .properties par service
├── keycloak/realm.json      # realm « ebanking » importé au démarrage
├── mysql/init.sh            # création des bases
├── docker-compose.yml       # MySQL, Kafka, Keycloak
├── .env.example
└── ebanking-frontend/
```

### 4.2 Discovery Service et Config Service

Le **Discovery Service** héberge Eureka, accessible sur `http://localhost:8761`. Les services peuvent ainsi se découvrir par nom plutôt que par adresse fixe.

Le **Config Service** est accessible sur `http://localhost:9999`. Il lit les propriétés centralisées depuis `config-repo` en mode `native`. La configuration commune regroupe notamment les adresses Eureka, certains paramètres Actuator et les informations partagées de vérification JWT.

Les fichiers locaux de chaque microservice contiennent principalement son nom et l'import Config Server :

```properties
spring.application.name=account-service
spring.config.import=configserver:http://localhost:9999
```

Les profils actifs (`spring.profiles.active=dev`, lorsque nécessaires) sont déclarés dans la configuration locale, et non dans une réponse Config Server spécifique à un profil.

### 4.3 API Gateway

Gateway expose les APIs à travers le port `8888`. Ses routes utilisent les noms Eureka, par exemple :

```properties
spring.cloud.gateway.server.webflux.routes[0].id=customer-service
spring.cloud.gateway.server.webflux.routes[0].uri=lb://customer-service
spring.cloud.gateway.server.webflux.routes[0].predicates[0]=Path=/api/customers/**
```

Il permet également d'accéder à une interface **Swagger UI centralisée**, agrégeant les spécifications OpenAPI de Customer Service et Account Service.

### 4.4 Customer Service

Le service de gestion des clients expose les opérations CRUD et la recherche par nom ou email. Il utilise une architecture en couches :

```text
CustomerRestController
        ↓
CustomerService (interface)
        ↓
CustomerServiceImpl
        ↓
CustomerRepository → customer_db

CustomerMapper (MapStruct)
CustomerDTO / CustomerRequest
```

Les contraintes essentielles incluent la validation des champs, l'unicité de l'adresse email et la gestion des erreurs (`400`, `404`, `409`). Un utilisateur `CUSTOMER` ne peut consulter que son propre profil, grâce à l'association `customerId` présente dans le jeton validé.

### 4.5 Account Service

Le modèle bancaire distingue deux types de comptes via **l'héritage JPA `SINGLE_TABLE`** :

- **CurrentAccount :** compte courant avec découvert autorisé (`overdraft`).
- **SavingAccount :** compte épargne avec taux d'intérêt (`interestRate`).

Les comptes contiennent notamment un UUID, le `customerId`, un solde en `BigDecimal`, un état (`CREATED`, `ACTIVATED`, `SUSPENDED`) et une date de création.

La table des opérations conserve les mouvements de type `CREDIT` ou `DEBIT`, le montant, la date, le compte et le solde après opération. Un virement engendre deux enregistrements, liés par une même référence de transfert.

**Règles métier mises en œuvre :**

- Virement atomique grâce aux transactions Spring `@Transactional`.
- Verrouillage pessimiste des lignes concernées pour limiter les conflits d'accès concurrents.
- Historique des mouvements paginé.
- Clé `Idempotency-Key` requise pour les opérations financières ; les requêtes déjà traitées ne sont pas exécutées une deuxième fois.

Le mécanisme actuel de protection contre les doublons rejette une clé déjà enregistrée ; il ne réémet pas encore automatiquement la réponse originale.

### 4.6 OpenFeign et Circuit Breaker

Lors de l'ouverture d'un compte, **Account Service** vérifie l'identité du client auprès de **Customer Service** grâce à OpenFeign.

Cette communication est entourée d'un **Circuit Breaker Resilience4j**, configuré avec un seuil d'échec, une fenêtre de calcul et des états `CLOSED`, `OPEN` et `HALF_OPEN`. Les appels refusés ou temporairement impossibles ne provoquent pas la création d'un compte sans validation du client.

L'identité du jeton est transmise explicitement à l'appel Feign pour préserver le contexte de sécurité, y compris lorsque le traitement passe par le Circuit Breaker.

### 4.7 Principaux endpoints REST

Les chemins ci-dessous sont accessibles à travers `http://localhost:8888`. Les endpoints de crédit et de notification sont décrits en section 8.

| Service  | Méthode  | Endpoint                                       | Fonction                                   |
| -------- | -------- | ---------------------------------------------- | ------------------------------------------ |
| Customer | `GET`    | `/api/customers`                               | Liste des clients (ADMIN)                  |
| Customer | `GET`    | `/api/customers/search?keyword=`               | Recherche (ADMIN)                          |
| Customer | `GET`    | `/api/customers/me`                            | Profil du client connecté                  |
| Customer | `GET`    | `/api/customers/{id}`                          | Profil autorisé                            |
| Customer | `POST`   | `/api/customers`                               | Création de client (ADMIN)                 |
| Customer | `PUT`    | `/api/customers/{id}`                          | Modification (ADMIN)                       |
| Customer | `DELETE` | `/api/customers/{id}`                          | Suppression (ADMIN)                        |
| Account  | `GET`    | `/api/accounts`                                | Tous les comptes (ADMIN)                   |
| Account  | `GET`    | `/api/accounts/me`                             | Comptes du client connecté                 |
| Account  | `GET`    | `/api/accounts/{id}`                           | Détails d'un compte autorisé               |
| Account  | `GET`    | `/api/accounts/customer/{customerId}`          | Comptes d'un client autorisé               |
| Account  | `POST`   | `/api/accounts/current`                        | Ouverture d'un compte courant (ADMIN)      |
| Account  | `POST`   | `/api/accounts/saving`                         | Ouverture d'un compte épargne (ADMIN)      |
| Account  | `POST`   | `/api/accounts/{id}/credit`                    | Crédit                                     |
| Account  | `POST`   | `/api/accounts/{id}/debit`                     | Débit                                      |
| Account  | `POST`   | `/api/accounts/transfer`                       | Virement                                   |
| Account  | `GET`    | `/api/accounts/{id}/operations?page=0&size=10` | Historique paginé                          |
| Chatbot  | `POST`   | `/api/chat`                                    | Question au modèle Ollama, avec JWT        |

Les réponses d'erreur utilisent notamment `ProblemDetail`. Les opérations de crédit, débit et virement nécessitent un en-tête `Idempotency-Key` contenant un UUID.

---

## 5. Frontend — Angular

### 5.1 Organisation

Le frontend existant a été conservé et adapté. Il repose sur **Angular 21**, des **composants standalone**, le **lazy loading**, les **Reactive Forms**, **RxJS** et les **Signals**.

```text
ebanking-frontend/src/app/
├── models/        auth, customer, account, credit, notification
├── services/      auth (keycloak-js), customer, account, credit, notification, chat
├── interceptors/  auth.interceptor.ts   # jeton Bearer + rafraîchissement
├── guards/        auth.guard.ts         # authGuard, adminGuard, advisorGuard, customerGuard
└── components/
    ├── navbar/  customers/  customer-form/  accounts/  chat/
    ├── my-credits/        # client : dépôt, notifications, code Discord, historique
    └── advisor-credits/   # conseiller : tableau de bord, filtres, décision
```

### 5.2 Connexion Keycloak

Il n'y a plus de formulaire de connexion dans Angular : au démarrage, `keycloak-js` redirige vers la page de connexion Keycloak (flux **Authorization Code avec PKCE**, `login-required`). Le jeton d'accès, valable 15 minutes, est rafraîchi par l'intercepteur HTTP avant chaque appel `/api` et placé dans l'en-tête `Authorization: Bearer`.

Après connexion, l'utilisateur est redirigé selon son rôle : `ADMIN` vers les clients, `CUSTOMER` vers ses comptes, `ADVISOR` vers les demandes de crédit.

### 5.3 Fonctionnalités de l'interface

| Rôle | Écrans |
| --- | --- |
| `ADMIN` | Clients (CRUD, recherche), comptes (ouverture, crédit, débit, virement), assistant IA |
| `CUSTOMER` | Ses comptes et opérations, **Credit** : dépôt d'une demande, historique, notifications, code de liaison Discord |
| `ADVISOR` | **Credit requests** : compteurs, délai moyen, filtre par période, filtre par statut, décision avec motif |

Les routes sont protégées par `authGuard`, `adminGuard`, `advisorGuard` et `customerGuard`. Ces gardes améliorent l'expérience ; **les droits sont appliqués par les APIs**, jamais seulement par l'interface.

### 5.4 Communication avec Gateway

En développement, Angular utilise un proxy local :

```json
{
  "/api/**": {
    "target": "http://localhost:8888",
    "secure": false,
    "changeOrigin": true
  }
}
```

La valeur `apiUrl` est `/api`. Cela évite de disperser les adresses et ports des microservices dans le code frontend.

---

## 6. Chatbot — Spring AI, Ollama et Discord

### 6.1 Changement par rapport au chatbot initial

La version initiale du projet reposait sur **OpenAI GPT-4o**, un mécanisme **RAG** avec recherche vectorielle et une interface **Telegram**. La refonte utilise :

- **Spring AI** pour appeler un modèle conversationnel, avec **Ollama** et le modèle local `qwen2.5:0.5b`.
- **Angular** pour le chat web authentifié (`POST /api/chat`).
- **JDA** pour les commandes Discord.
- Un **client MCP** pour les commandes bancaires (section 8.6).

### 6.2 Chat Service

```text
chat-service/
├── config/SecurityConfig.java
├── dtos/        ChatRequest, ChatResponse
├── services/    ChatService.java
├── web/         ChatController, ChatExceptionHandler
└── discord/
    ├── DiscordBotManager.java       # connexion, enregistrement des 4 commandes
    ├── DiscordCommandListener.java  # /ask, /link, /credit (+ boutons), /status
    ├── CreditMcpClient.java         # seul point d'accès MCP
    └── BotTokenCustomizer.java      # jeton Keycloak du bot
```

### 6.3 Commandes Discord

| Commande | Rôle | Passe par |
| --- | --- | --- |
| `/ask question` | Question générale à l'assistant | `ChatService` → Ollama |
| `/link code` | Associe le compte Discord au profil E-Bank | outil MCP `link_discord` |
| `/credit amount months` | Récapitulatif, puis dépôt après **Confirm** | outil MCP `submit_credit_request` |
| `/status` | Liste les demandes et leur statut | outil MCP `get_my_requests` |

Les réponses sont **éphémères** (visibles seulement par l'auteur) et les commandes ne fonctionnent que dans le serveur de test configuré. Les commandes bancaires n'utilisent pas le modèle de langage : un modèle de 0,5 milliard de paramètres ne choisit pas des outils de façon fiable, et un dépôt d'argent ne doit pas dépendre d'une déduction du modèle. Les outils MCP sont donc appelés directement par le code ; ils restent utilisables par un agent plus capable.

---

## 7. Sécurité avec Keycloak

### 7.1 Authentification

**Keycloak** (realm `ebanking`, port 8180) remplace `auth-service`. Le realm est décrit par `keycloak/realm.json`, importé au démarrage du conteneur : le lancement est reproductible, sans configuration manuelle.

| Client Keycloak | Type | Usage |
| --- | --- | --- |
| `ebanking-angular` | public, Authorization Code + **PKCE (S256)** | Connexion des utilisateurs depuis Angular |
| `ebanking-bot` | confidentiel, **client credentials** (compte de service) | Identité technique du bot Discord, rôle `BOT` |

Chaque jeton d'accès (RS256, **15 minutes**) contient : l'émetteur (`iss`), l'audience `ebanking-api` (mapper d'audience), la liste plate des rôles (`roles`) et, pour un client, le **`customerId`** (attribut modifiable uniquement par un administrateur : un utilisateur ne peut pas le changer).

### 7.2 Validation côté services

Chaque microservice est un **serveur de ressources OAuth 2.0** (Spring Security). Il télécharge les clés publiques de Keycloak (JWKS, `.../protocol/openid-connect/certs`) et contrôle la signature, l'émetteur, l'audience `ebanking-api` et la validité temporelle. Les valeurs sont dans `config-repo/application.properties` (`app.security.jwt.*`). La Gateway applique une première barrière ; **chaque service revérifie le jeton et les droits** (défense en profondeur).

### 7.3 Autorisation

| Rôle | Accès |
| --- | --- |
| `ADMIN` | Clients et comptes, crédit de compte (réservé), assistant IA |
| `CUSTOMER` | Ses propres données, dépôt de demandes de crédit, **ses seules demandes**, ses notifications, code Discord |
| `ADVISOR` | Toutes les demandes de crédit, décisions, tableau de bord |
| `BOT` | Uniquement `/mcp` de `credit-service` |

Règles importantes :

- Le `customerId` d'une demande vient **toujours du jeton**, jamais du corps de la requête.
- Un client qui lit la demande d'un autre client reçoit **403**.
- Un client qui appelle le tableau de bord ou une décision reçoit **403** ; un conseiller n'a pas accès aux clients ni aux comptes.
- Une demande déjà traitée ne peut plus être modifiée (**409**).
- `/mcp` n'est pas exposé par la Gateway, et un jeton qui n'a pas le rôle `BOT` y est refusé.

### 7.4 Secrets

Les mots de passe, le secret du client `ebanking-bot` et le jeton Discord sont fournis par `.env` (Docker Compose) ou par variables d'environnement. Le fichier `.env` est ignoré par Git ; `.env.example` ne contient que des valeurs d'exemple.

---

## 8. Extension crédit

### 8.1 credit-service : demandes

Le service possède sa base `credit_db`. Une demande contient : référence (`CR-` + 8 caractères hexadécimaux), client, montant, durée en mois (1 à 360), canal (`WEB` ou `DISCORD`), statut (`PENDING`, `APPROVED`, `REJECTED`), dates de dépôt et de décision, conseiller, motif. La demande est **versionnée** (verrouillage optimiste) : deux conseillers ne peuvent pas la traiter en même temps.

```text
CreditRestController ─┐
CreditMcpTools (MCP) ─┴─> CreditService ──> CreditRequestRepository ──> credit_db
                              └─ publie un événement applicatif ──> CreditEventPublisher ──> Kafka
```

Les deux canaux appellent la même méthode `CreditService.submit(customerId, amount, months, channel)`.

### 8.2 API REST (via la Gateway)

| Méthode | Endpoint | Rôle | Fonction |
| --- | --- | --- | --- |
| `POST` | `/api/credits` | CUSTOMER | Dépôt d'une demande (`amount`, `durationMonths`) ; renvoie la référence et le statut `PENDING` |
| `GET` | `/api/credits/me` | CUSTOMER | Mes demandes |
| `GET` | `/api/credits/{reference}` | CUSTOMER (propriétaire) ou ADVISOR | Détail ; **403** pour un autre client |
| `GET` | `/api/credits?status=` | ADVISOR | Liste, filtre de statut |
| `GET` | `/api/credits/stats?from=&to=` | ADVISOR | Compteurs et délai moyen, filtre de période de dépôt |
| `POST` | `/api/credits/{reference}/decision` | ADVISOR | `approved` + `reason` (obligatoire) ; **409** si déjà traitée |
| `POST` | `/api/credits/discord/link-code` | CUSTOMER | Code de liaison Discord (6 caractères, 10 minutes, usage unique) |
| `GET` | `/api/notifications/me` | CUSTOMER | Mes notifications |

Swagger UI centralisé : `http://localhost:8888/swagger-ui/index.html` (spécifications Customer, Account, Credit et Notification).

### 8.3 Tableau de bord conseiller

Le tableau de bord affiche les demandes **en attente, acceptées et refusées** et le **délai moyen** entre le dépôt et la décision des demandes traitées. Un filtre de période (date de dépôt, du/au) recalcule les quatre indicateurs. Les demandes des deux canaux alimentent les mêmes compteurs, la colonne *Channel* indique l'origine (`WEB` ou `DISCORD`). Un filtre de statut et un panneau de décision (obligatoirement avec motif) complètent l'écran.

### 8.4 Kafka

**Broker.** Un seul nœud `apache/kafka:4.1.0` (mode KRaft) démarré par Docker Compose, accessible sur `localhost:9092`.

**Topic.** `credit-events`, créé au démarrage par `credit-service` (bean `NewTopic`, 1 partition, 1 réplique).

**Clé.** La **référence de la demande** : tous les événements d'une même demande vont dans la même partition et restent dans l'ordre.

**Événement** (JSON) :

```json
{
  "eventId": "1fba026b-cd6d-46bc-aedf-ada95ef72782",
  "type": "DECIDED",
  "reference": "CR-D1B0109A",
  "customerId": 1,
  "status": "APPROVED",
  "reason": "Not good",
  "channel": "WEB",
  "occurredAt": "2026-12-12T12:36:17.691285007Z"
}
```

`type` vaut `SUBMITTED` (à la création, quel que soit le canal) ou `DECIDED` (après la décision). `eventId` est un UUID unique par événement.

**Publication après l'enregistrement.** `CreditService` publie un événement applicatif dans la transaction ; `CreditEventPublisher` l'écoute avec `@TransactionalEventListener(phase = AFTER_COMMIT)` et l'envoie à Kafka seulement **après le commit**. Une demande qui échoue à l'enregistrement ne produit donc aucun événement.

**Configuration (`config-repo`).**

| Fichier | Propriété | Valeur |
| --- | --- | --- |
| `credit-service.properties` | `spring.kafka.bootstrap-servers` | `${KAFKA_BOOTSTRAP:localhost:9092}` |
| | `spring.kafka.producer.value-serializer` | `org.springframework.kafka.support.serializer.JacksonJsonSerializer` |
| | `spring.kafka.producer.properties[spring.json.add.type.headers]` | `false` (le consommateur a sa propre classe) |
| `notification-service.properties` | `spring.kafka.consumer.group-id` | `notifications` |
| | `spring.kafka.consumer.auto-offset-reset` | `earliest` (un nouveau groupe lit le topic depuis le début) |
| | `spring.kafka.consumer.value-deserializer` | `...JacksonJsonDeserializer` |
| | `spring.kafka.consumer.properties[spring.json.value.default.type]` | `com.ebanking.notification_service.events.CreditEvent` |
| | `spring.kafka.consumer.properties[spring.json.use.type.headers]` | `false` |

**Commandes utiles.**

```bash
# Lister les topics
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --list

# Voir les événements
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic credit-events --from-beginning

# Rejouer les événements (notification-service arrêté)
docker compose exec kafka /opt/kafka/bin/kafka-consumer-groups.sh \
  --bootstrap-server localhost:9092 --group notifications \
  --reset-offsets --to-earliest --topic credit-events --execute
```

### 8.5 notification-service

Le service s'abonne à `credit-events` (groupe `notifications`) et **ignore tout sauf `DECIDED`**. L'événement contient tout ce qu'il faut : le service n'appelle aucun autre service. La notification (client, référence, message, date) est enregistrée dans `notification_db`.

**Idempotence.** La colonne `eventId` porte une **contrainte d'unicité**. Kafka garantit au moins une livraison : si le même événement arrive deux fois (rejeu, redémarrage avant validation de l'offset), la seconde insertion est refusée par la base, le doublon est détecté (`DataIntegrityViolationException`) et ignoré. Le client voit une seule notification.

**Consommateur arrêté.** Les événements restent dans Kafka ; au redémarrage, le service reprend à son dernier offset et crée les notifications manquantes.

### 8.6 MCP et bot Discord

`credit-service` est un **serveur MCP** (Spring AI, transport HTTP streamable, chemin `/mcp`) qui offre trois outils :

| Outil | Fonction |
| --- | --- |
| `link_discord(code, discordUserId)` | Valide le code de liaison et enregistre le lien Discord ↔ client |
| `submit_credit_request(discordUserId, amount, durationMonths)` | Crée la demande avec le canal `DISCORD` |
| `get_my_requests(discordUserId)` | Liste les demandes du client lié |

`chat-service` est le **client MCP**. Pour s'identifier, `BotTokenCustomizer` obtient auprès de Keycloak un jeton du client `ebanking-bot` (flux *client credentials*), le conserve jusqu'à son expiration et l'ajoute à chaque requête MCP.

**Liaison du compte.** Le client est connecté dans Angular ; il demande un code (« Get a link code »), puis saisit `/link code:XXXXXX` dans Discord. Le code est à usage unique et valable 10 minutes. L'identité du client est donc **prouvée par la connexion Keycloak**, pas par une déclaration dans Discord.

**Confirmation explicite.** `/credit` ne dépose rien : il affiche un récapitulatif (montant, durée) avec deux boutons **Confirm** et **Cancel**, visibles de l'auteur seul. La demande n'est créée qu'après *Confirm*. Un échange abandonné avant la confirmation ne crée aucune demande : le bot ne conserve aucun état, tout est dans l'identifiant du bouton.

**Indisponibilité.** Si `credit-service` ne répond pas, le bot affiche « The banking service is unavailable » : aucune demande n'est créée.

### 8.7 Extension choisie : suivi des demandes via le chatbot

L'outil MCP `get_my_requests` et la commande `/status` permettent au client de consulter, depuis Discord, **le statut de ses propres demandes** (référence, montant, durée, statut et motif de la décision). L'outil ne prend jamais de `customerId` en paramètre : le client est retrouvé à partir du lien Discord enregistré, un utilisateur non lié reçoit seulement un message l'invitant à se lier.

---

## 9. Diagrammes de conception

### 9.1 Architecture de l'extension

![Architecture de l'extension crédit](resources/architecture_suite.png)

### 9.2 Modèle métier principal

![Diagramme de classes pour eBanking](resources/class_diagram.png)

### 9.3 Séquence : ouverture d'un compte

![Diagramme de séquence pour overture d'un compte](resources/sequence_diagram_ouverture_compte.png)

### 9.4 Séquence : virement atomique

![Diagramme de séquence pour un virement atomique](resources/sequence_diagram_virement_atomique.png)

---

## 10. Installation et exécution locale

### 10.1 Prérequis

Docker, Java 21, Node.js, [Ollama](https://ollama.com) avec le modèle `ollama pull qwen2.5:0.5b`. Pour Discord : une application bot invitée sur un serveur de test.

### 10.2 Démarrage

1. **Variables.** `cp .env.example .env`, puis choisir les mots de passe (`DB_USER`, `DB_PASSWORD`, `DB_ROOT_PASSWORD`, `KEYCLOAK_ADMIN_PASSWORD`, `DEMO_PASSWORD`, `BOT_CLIENT_SECRET`).
2. **Infrastructure.** `docker compose up -d` démarre MySQL (3306), Kafka (9092) et Keycloak (8180, realm importé). `mysql/init.sh` crée les quatre bases sur un volume vide. Si un MySQL tourne déjà sur le port 3306, l'arrêter d'abord.
3. **Variables des services.** Spring ne lit pas `.env` : définir dans le terminal ou l'IDE de chaque service `DB_USER` et `DB_PASSWORD` (mêmes valeurs que `.env`) ; pour `chat-service`, ajouter `BOT_CLIENT_SECRET` et, pour Discord, `DISCORD_ENABLED=true`, `DISCORD_BOT_TOKEN` et `DISCORD_GUILD_ID`.
4. **Services Spring, dans cet ordre :** `discovery-service`, `config-service`, puis `gateway-service`, `customer-service`, `account-service`, `credit-service`, `notification-service`, `chat-service`. Le dossier de `config-service` doit être le dossier courant au lancement.
5. **Frontend.** `cd ebanking-frontend && npm ci && npm start`, puis ouvrir `http://localhost:4200`.

| Variable | Utilisée par | Rôle |
| --- | --- | --- |
| `DB_USER`, `DB_PASSWORD` | customer, account, credit, notification | Accès MySQL |
| `DB_HOST` | idem | Hôte MySQL (défaut `localhost`) |
| `KAFKA_BOOTSTRAP` | credit, notification | Adresse Kafka (défaut `localhost:9092`) |
| `BOT_CLIENT_SECRET` | Keycloak (import), chat | Secret du client `ebanking-bot` |
| `CREDIT_SERVICE_URL` | chat | Adresse du serveur MCP (défaut `http://localhost:8085`) |
| `DISCORD_ENABLED`, `DISCORD_BOT_TOKEN`, `DISCORD_GUILD_ID` | chat | Activation et accès du bot Discord |

**Volume MySQL déjà existant.** `init.sh` ne s'exécute que sur un volume vide ; créer alors les bases manquantes :

```bash
docker compose exec mysql mysql -uroot -p -e "CREATE DATABASE credit_db; CREATE DATABASE notification_db; GRANT ALL ON credit_db.* TO '<DB_USER>'@'%'; GRANT ALL ON notification_db.* TO '<DB_USER>'@'%';"
```

**Modification du realm.** Keycloak n'importe le realm que s'il n'existe pas : après avoir modifié `keycloak/realm.json`, lancer `docker compose up -d --force-recreate keycloak`.

### 10.3 Comptes de démonstration

Mot de passe commun : la valeur de `DEMO_PASSWORD`.

| Utilisateur | Rôle | `customerId` | Usage |
| --- | --- | --- | --- |
| `admin` | `ADMIN` | | Création des clients et des comptes |
| `advisor` | `ADVISOR` | | Traitement des demandes, tableau de bord |
| `client1` | `CUSTOMER` | 1 | Client de démonstration |
| `client2` | `CUSTOMER` | 2 | Second client (test d'accès interdit) |

Sur une base vide, se connecter avec `admin` et créer deux clients : ils reçoivent les identifiants 1 et 2. Le compte technique `service-account-ebanking-bot` (rôle `BOT`) appartient au client `ebanking-bot` et n'a pas de mot de passe.

### 10.4 Adresses utiles

| Adresse | Contenu |
| --- | --- |
| `http://localhost:4200` | Application Angular |
| `http://localhost:8888/swagger-ui/index.html` | Swagger centralisé |
| `http://localhost:8761` | Eureka |
| `http://localhost:8180` | Keycloak (console : `admin` / `KEYCLOAK_ADMIN_PASSWORD`) |

---

## 11. Démonstration et scénarios à tester

Tous les scénarios utilisent des données fictives et le compte `client1`.

### 11.1 Connexion

![Page de connexion Keycloak](resources/keycloak_login.png)

L'application redirige vers Keycloak ; après connexion, l'utilisateur arrive sur l'écran de son rôle.

### 11.2 Scénario A — dépôt web, décision, notification

1. Connecté en `client1`, ouvrir **Credit**, saisir un montant et une durée, puis valider : la **référence** est affichée et la demande apparaît en `PENDING` dans l'historique.

![Dépôt depuis Angular](resources/credit_client_soumission.png)

2. Connecté en `advisor`, la demande apparaît dans le tableau de bord (1 en attente).

![Vue du conseiller](resources/credit_conseiller_liste.png)

3. Le conseiller décide avec un motif. Deux événements ont été publiés sur Kafka, clé = référence (`SUBMITTED` puis `DECIDED`) :

![Événements Kafka](resources/kafka_evenements_console.png)

4. Le client voit le statut, le motif et la **notification** :

![Notification et statut côté client](resources/credit_client_notification.png)

### 11.3 Scénario B — dépôt par Discord via MCP

1. Les quatre commandes sont enregistrées dans le serveur de test :

![Commandes Discord](resources/discord_commandes.png)

2. Avant la liaison, le bot ne connaît pas l'utilisateur :

![Compte non lié](resources/discord_status_non_lie.png)

3. Dans Angular, le client demande un code de liaison :

![Code de liaison dans Angular](resources/discord_code_lien_web.png)

4. `/link code:XXXXXX` lie le compte ; `/status` liste alors ses demandes (celles déposées depuis Angular y figurent) :

![Liaison et statut](resources/discord_lien_et_status.png)

5. `/credit amount:… months:…` affiche un récapitulatif ; après **Confirm**, la référence est renvoyée :

![Dépôt Discord](resources/discord_credit_soumis.png)

6. **Même client, deux canaux.** Le conseiller retrouve les deux demandes ; la colonne *Channel* indique `WEB` ou `DISCORD`, et les mêmes compteurs les prennent en compte :

![Les deux canaux dans l'interface conseiller](resources/credit_conseiller_dashboard.png)

7. Le conseiller traite la demande venue de Discord ; le client la voit rejetée avec son motif dans `/status` (et dans Angular) :

![Statut après décision](resources/discord_status_rejete.png)

### 11.4 Scénario C — droits d'accès

Avec le jeton d'un client (Swagger, bouton *Authorize*, ou `curl` avec `Authorization: Bearer <jeton>`) :

| Appel | Résultat attendu |
| --- | --- |
| `client2` : `GET /api/credits/{référence d'une demande de client1}` | **403** |
| `client1` : `GET /api/credits/stats` | **403** |
| `client1` : `POST /api/credits/{référence}/decision` | **403** |
| `advisor` : `GET /api/customers` | **403** |
| Sans jeton : n'importe quel `/api/credits` | **401** |
| `client1` : `POST http://localhost:8085/mcp` | **403** (réservé au rôle `BOT`) |
| `advisor` : seconde décision sur la même demande | **409** |

### 11.5 Scénario D — dépôt Discord interrompu avant confirmation

1. Saisir `/credit amount:3000 months:24` : le récapitulatif s'affiche.
2. Ne pas confirmer, ou appuyer sur **Cancel** : le message devient « Request cancelled. Nothing was submitted. ».
3. `/status` et l'interface conseiller ne montrent **aucune** nouvelle demande.

### 11.6 Scénario E — notifications, arrêt et rejeu

1. Arrêter `notification-service`.
2. Le conseiller traite une demande ; l'événement `DECIDED` reste dans Kafka.
3. Redémarrer `notification-service` : la notification apparaît chez le client.
4. Arrêter le service, remettre l'offset du groupe au début (commande de la section 8.4), redémarrer : le service relit tous les événements et **aucune notification en double** n'apparaît (contrainte d'unicité sur `eventId`).

### 11.7 Scénario F — indisponibilité de credit-service (observabilité)

1. Arrêter `credit-service`.
2. `/status` dans Discord répond « The banking service is unavailable. Please try again later. » ; `/credit` ne crée rien.
3. La panne se localise en suivant le chemin Discord → `chat-service` (log de l'appel MCP en échec) → `credit-service` (absent d'Eureka, `http://localhost:8761`).

![Message de service indisponible](resources/discord_service_indisponible.png)

### 11.8 Infrastructure et écrans existants

![Eureka Dashboard](resources/eureka_dashboard.png)

URL : `http://localhost:8761` — enregistrement des services.

![Swagger dashboard pour service compte](resources/swagger_account_service.png)

![Swagger dashboard pour service client](resources/swagger_customer_service.png)

URL : `http://localhost:8888/swagger-ui/index.html` — spécifications centralisées, tests avec un jeton.

![Gestion des clients](resources/page_client.png)

![Gestion des comptes](resources/page_accounts.png)

![Détails compte](resources/account_details.png)

![Gestion des comptes côté Client](resources/page_accounts_side_client.png)

![Page conversation IA](resources/ai_chat.png)

![Conversation IA dans Discord](resources/ask_discord.png)

La commande `/ask question: ...` utilise la même logique Spring AI / Ollama que le chat web.

---

## 12. Tests et validation

**Tests automatisés fournis.**

| Module | Test | Vérifie |
| --- | --- | --- |
| `credit-service` | `CreditRequestTest` | Une demande ne peut être décidée qu'une fois |
| `credit-service` | `CreditMcpToolsTest` | Utilisateur non lié refusé, code à usage unique, dépôt pour son propre client avec le canal `DISCORD`, montant invalide |
| `notification-service` | `CreditEventListenerTest` | `SUBMITTED` ignoré, notification créée pour le bon client, doublon ignoré |
| `chat-service` | `CreditMcpClientTest` | Nettoyage du texte renvoyé par un outil |
| `ebanking-frontend` | 7 tests Vitest (`ng test`) | Composants et services principaux |

Commandes : `./mvnw test` dans chaque service, `npm test` dans `ebanking-frontend`.

**Vérifications fonctionnelles** (captures de la section 11 pour les scénarios A et B) :

| Domaine | Vérifications réalisées |
| --- | --- |
| Infrastructure | Inscription Eureka, lecture Config Server, routage Gateway |
| Customers / Accounts | CRUD, solde, historique paginé, virement atomique, protection des doublons |
| Résilience | Circuit Breaker `CLOSED`, `OPEN`, `HALF_OPEN` |
| Keycloak | Connexion des quatre comptes, rôles, `customerId`, audience, jeton du bot |
| Crédit | Dépôt web, décision avec motif, statistiques |
| Kafka | Événements `SUBMITTED` et `DECIDED` visibles avec le consommateur console |
| Notifications | Notification affichée au client après décision |
| Discord / MCP | `/link`, `/status`, `/credit`, canal `DISCORD` visible chez le conseiller, indisponibilité du service |
| IA | Appel Ollama via Spring AI, depuis Angular et Discord |

---

## 13. Limites et perspectives

- **Pas d'outbox transactionnelle.** L'événement est envoyé après le commit : si le service s'arrête exactement entre le commit et l'envoi, l'événement est perdu. Une table *outbox* lue par un relais résoudrait ce cas.
- **Livraison au moins une fois.** Les doublons sont gérés par `eventId` côté consommateur, pas par le producteur.
- **Codes de liaison en mémoire.** Un redémarrage de `credit-service` annule les codes en cours (le client en demande un nouveau).
- **Confiance dans le bot.** `credit-service` croit le bot sur l'identifiant Discord ; la protection est que seul le jeton `BOT` atteint `/mcp`. Le secret du bot doit donc rester secret.
- **Modèle de langage local.** Les outils MCP sont appelés directement par les commandes ; un modèle plus capable permettrait un dialogue libre.
- **Kafka à un nœud** et un seul topic : adapté au développement, pas à la production.
- **Environnement de développement.** Keycloak en mode `start-dev`, HTTP sans TLS, secrets d'exemple.
- **`auth-service`** est conservé dans le dépôt mais n'est plus utilisé.
- **Perspectives :** journal d'audit par un second consommateur Kafka, notifications Discord à la décision, vue de lecture alimentée par les événements, traçage distribué du dépôt au service de crédit.

---

## 14. Conclusion

Le projet est passé d'un monolithe à une application distribuée Spring, puis a été complété par un parcours de crédit de bout en bout : identité centralisée avec **Keycloak**, deux canaux de dépôt (Angular et chatbot via **MCP**) qui partagent la même logique métier, et un échange asynchrone par **Kafka** avec une consommation idempotente.

Il a notamment consolidé les compétences suivantes :

- **Architecture microservices :** services spécialisés, bases indépendantes, découverte et configuration centralisée.
- **Communication et résilience :** REST, Gateway, OpenFeign, Circuit Breaker, événements asynchrones.
- **Sécurité :** OpenID Connect avec PKCE, serveurs de ressources OAuth 2.0, rôles, contrôle d'appartenance et identité technique du bot.
- **Événements :** publication après commit, clé de partition, idempotence, rejeu.
- **IA et outils :** Spring AI, Ollama, serveur et client MCP.
- **Frontend moderne :** Angular standalone, Signals, `keycloak-js`.
- **Sécurité :** émission et validation de JWT RSA, autorisation par rôle et contrôle d'appartenance aux comptes.
- **Frontend moderne :** Angular standalone, RxJS, Signals et formulaires réactifs.
- **IA locale :** Spring AI et Ollama, avec exposition d'un même assistant depuis le web et Discord.
