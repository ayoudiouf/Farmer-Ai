# FarmerAI — Structure du projet

[![CI](https://github.com/ayoudiouf/Farmer-Ai/actions/workflows/ci.yml/badge.svg)](https://github.com/ayoudiouf/Farmer-Ai/actions/workflows/ci.yml)

Architecture sur le modèle SmartMifin : **Spring Boot** (backend) + **Angular** (frontend), JWT, PostgreSQL, Hibernate.

## Structure

```
farmerai/
├── backend/     # API Spring Boot
│   └── src/main/java/sn/farmerai/
│       ├── config/       # Sécurité, JWT
│       ├── controller/   # Endpoints REST (auth, diagnostics, invité, admin, USSD…)
│       ├── model/        # Entités JPA (User, Diagnostic, GuestUsage, PageView…)
│       ├── rag/          # Conseils RAG + diagnostic Claude Vision
│       ├── repository/   # Repositories Spring Data
│       └── dto/          # Objets de transfert
└── frontend/    # App Angular (standalone components)
    └── src/app/
        ├── core/         # Services, guards, intercepteurs
        └── features/     # accueil, auth, diagnostic, dashboard, admin, profil…
```

## Démarrage rapide

### Backend
```bash
cd backend
# créer la base PostgreSQL "farmerai_db" au préalable
mvn spring-boot:run
```
API disponible sur `http://localhost:8080/api`

### Frontend
```bash
cd frontend
npm install
ng serve
```
App disponible sur `http://localhost:4200`

## Ce qui est déjà en place
- Authentification JWT complète (register/login + `JwtAuthFilter` qui valide le token sur chaque requête protégée)
- Entité `User` (avec langue locale, région, rôle)
- Diagnostic photo **connecté au microservice CNN réel** (`cnn-service/`) + **stockage local durable des photos** (`PhotoStorageService`)
- **Fallback Claude Vision** (`ClaudeVisionDiagnosticService`) : si le microservice CNN est indisponible, la photo est analysée par l'API Claude (vision), qui vérifie d'abord qu'il s'agit bien d'une plante (sinon erreur `PHOTO_INVALIDE`) puis renvoie culture, diagnostic, niveau de confiance et symptômes
- **Mode invité** (`GuestController`, `GuestTrackingService`) : essai sans compte avec quota (3 essais au total dont 2 diagnostics photo par appareil, 15 essais max par IP et par jour, configurables dans `app.auth.guest`) ; les diagnostics faits en invité sont rattachés au compte à l'inscription
- **Pages admin** (`/admin`, protégée par `adminGuard` et `/api/admin/stats`) : vue d'ensemble (activité quotidienne, pages consultées, cultures et maladies fréquentes, régions), transactions et abonnements, trafic et sessions en direct, activité diagnostique. Le rôle ADMIN est attribué aux numéros listés dans `ADMIN_TELEPHONES` après vérification OTP
- **Module RAG conseils agronomiques** : 21 fiches INERA/FAO en JSON (`resources/fiches-agronomiques/`) couvrant mil, sorgho, arachide, niébé, maïs, riz, manioc, tomate, oignon, pastèque et le maraîchage (semis, fertilisation, maladies, variétés, irrigation, biopesticides), recherche par mots-clés (`RetrievalService`), génération de réponse via l'API Claude (`RagConseilService`) — endpoint `/api/conseils/demander`
- **Canal USSD** (`UssdController`) : menu *123# via webhook Africa's Talking, branché sur le même moteur RAG
- Dashboard Angular : historique des diagnostics + chat conseil agronomique
- Intercepteur JWT côté Angular + guards de route (`authGuard`, `adminGuard`)
- **Intégration continue** (`.github/workflows/ci.yml`) : `mvn test` sur le backend et build Angular du frontend à chaque push sur `main` et sur chaque pull request

## Ce qu'il reste à faire
1. **Entraîner le modèle CNN** avec un vrai dataset (voir `cnn-service/README.md`) — seule étape bloquante pour des diagnostics fiables
2. Continuer d'enrichir les fiches agronomiques (21 fiches aujourd'hui) avec le corpus INERA/FAO complet
3. Définir `ANTHROPIC_API_KEY` en variable d'environnement (jamais en dur dans le code) pour activer le module conseils et le fallback Claude Vision
4. Traduction wolof/diola/serere (mentionnée dans le pitch, pas encore branchée dans le RAG)
5. Passer le stockage photo en S3 (ou équivalent) quand le volume grandit (An 2, 5000+ utilisateurs) — un seul fichier à modifier (`PhotoStorageService`)
6. Intégration WhatsApp Business API (le canal USSD est prêt ; WhatsApp reste à faire sur le même modèle)

## Déploiement sur le Play Store (chemin recommandé : PWA + TWA)

Angular ne se publie pas nativement sur un store — c'est une app web. Le chemin le plus rapide :

1. Transformer l'app Angular en **PWA** (`ng add @angular/pwa`) → génère le `manifest.webmanifest` et le service worker.
2. Héberger le frontend en HTTPS (obligatoire pour une PWA).
3. Utiliser **Bubblewrap** (outil officiel Google) pour empaqueter la PWA en `.aab` (Android App Bundle) :
   ```bash
   npm i -g @bubblewrap/cli
   bubblewrap init --manifest https://ton-domaine.sn/manifest.webmanifest
   bubblewrap build
   ```
4. Créer un compte développeur Google Play (25$, paiement unique) et publier le `.aab` généré.

Cette approche te permet de garder un seul code Angular pour le web ET l'app Android, sans réécrire en Flutter/React Native.
