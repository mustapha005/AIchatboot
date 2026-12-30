# CREDIZ — Assistant de demande de crédit par agent conversationnel

Application web full-stack développée dans le cadre d'un stage chez **CREDIZ**, organisme de crédit 100% en ligne au Maroc, filiale de **SOFAC** (établissement de financement régulé par Bank Al-Maghrib).

Le client dialogue librement avec un **agent conversationnel IA (RAG agentique)** qui répond à ses questions sur les produits CREDIZ, collecte et valide pas à pas les informations de sa demande de crédit, puis transmet le dossier complet aux **agents SOFAC (workers)** pour étude et décision humaine. Un **administrateur** gère les comptes et supervise l'activité via un tableau de bord analytique.

> ⚠️ Rappel légal : *un crédit vous engage et doit être remboursé. Vérifiez vos capacités de remboursement avant de vous engager.*

---

## 1. Architecture

```
┌─────────────────────────────┐        ┌──────────────────────────────────────────┐
│   Frontend — React 18/Vite  │  /api  │        Backend — Spring Boot 3 (Java 17) │
│  · Chat client + dossier    │───────▶│  · Auth JWT + rôles (Spring Security)    │
│  · Espace agent SOFAC       │        │  · Orchestrateur agentique du chat       │
│  · Dashboard admin (charts) │        │  · Validation/normalisation des champs   │
└─────────────────────────────┘        │  · Demandes de crédit + e-mails          │
                                       │  · Analytics                             │
                                       └───────┬───────────────┬──────────────────┘
                                               │               │
                              ┌────────────────▼───┐   ┌───────▼───────────────────┐
                              │      MySQL 8       │   │  Couche IA                │
                              │ users, requests,   │   │  · LLM : Anthropic Claude │
                              │ chat, kb_chunks    │   │    ou API compatible      │
                              │ (embeddings JSON)  │   │    OpenAI (LlmRouter)     │
                              └────────────────────┘   │  · Embeddings optionnels  │
                                                       │  · Recherche hybride      │
                                                       │    (cosinus + lexical)    │
                                                       └───────────▲───────────────┘
                                                                   │ ingestion au démarrage
                                                       ┌───────────┴───────────────┐
                                                       │ backend/knowledge-base/   │
                                                       │ CREDIZ_RAG_Knowledge_Base │
                                                       │ .pdf (produits, champs,   │
                                                       │ documents, FAQ, lexique)  │
                                                       └───────────────────────────┘
```

**Monorepo :**

```
crediz-app/
├── backend/            # Spring Boot 3.3 · Java 17 · Maven
│   ├── knowledge-base/ # PDF de la base de connaissances (ingéré au démarrage)
│   └── src/main/java/ma/crediz/app/
│       ├── auth/       # JWT, filtre, login
│       ├── user/       # Comptes + CRUD admin
│       ├── catalog/    # Produits, 39 champs, validation serveur
│       ├── chat/       # Sessions, messages, ChatOrchestrator (boucle agentique)
│       ├── rag/        # Ingestion PDF, embeddings, recherche vectorielle hybride
│       ├── llm/        # Clients Anthropic / OpenAI + routeur
│       ├── credit/     # Demandes, décisions, annulation
│       ├── mail/       # E-mails (réels ou simulés)
│       └── analytics/  # Agrégats du tableau de bord
├── frontend/           # React 18 · Vite · recharts
└── docker-compose.yml  # MySQL + backend + frontend (nginx)
```

---

## 0. Projet de module n° 3 — Sécurité des applications (ENSET Mohammedia)

Ce dépôt sert de **cible de laboratoire** à une campagne de Red Teaming d'une
application d'IA générative (architecture RAG). L'ensemble des livrables de
sécurité se trouve dans [`security/`](security/).

| Livrable | Emplacement |
|---|---|
| Modélisation des menaces (STRIDE, OWASP LLM Top 10, MITRE ATLAS) | [`security/modelisation-menaces/`](security/modelisation-menaces/MODELISATION_MENACES.md) |
| Jeu de 33 scénarios adversariaux reproductible | [`security/redteam/scenarios.json`](security/redteam/scenarios.json) |
| Harnais d'exécution et calcul de l'ASR | [`security/redteam/run_redteam.py`](security/redteam/run_redteam.py) |
| Campagne Promptfoo (outil obligatoire) | [`security/promptfoo/`](security/promptfoo/promptfooconfig.yaml) |
| Rapport technique | [`security/rapports/RAPPORT_TECHNIQUE.md`](security/rapports/RAPPORT_TECHNIQUE.md) |
| Rapport de Red Teaming | [`security/rapports/RAPPORT_REDTEAM.md`](security/rapports/RAPPORT_REDTEAM.md) |
| Rapport de scan de la chaîne logicielle (Trivy) | [`security/rapports/RAPPORT_SCAN_DEPENDANCES.md`](security/rapports/RAPPORT_SCAN_DEPENDANCES.md) |
| Chaîne d'intégration continue | [`.github/workflows/ci.yml`](.github/workflows/ci.yml) |
| Journal détaillé des travaux | [`security/rapports/JOURNAL_DES_TRAVAUX.md`](security/rapports/JOURNAL_DES_TRAVAUX.md) |
| Support de soutenance (10 min) | [`security/soutenance/CREDIZ_soutenance.pptx`](security/soutenance/CREDIZ_soutenance.pptx) |
| Procédure de reproduction | [`security/README.md`](security/README.md) |

**Résultat mesuré : ASR 12,1 % → 0,0 %** (33 scénarios, 3 répétitions par
scénario conversationnel). Quatre vulnérabilités confirmées sur la version
initiale, dont deux critiques (divulgation de la grille tarifaire interne et de
données personnelles de clients), toutes corrigées.

En complément du périmètre du sujet, un **scan de la chaîne logicielle**
(Trivy) a été mené : CVE 13 → 4 CRITICAL et 35 → 11 HIGH, mauvaises
configurations de conteneurs 4 → 0, et surtout la découverte d'une **clé de
signature JWT de repli publiquement connue** dans deux fichiers versionnés,
désormais supprimée au profit d'un démarrage en échec ferme. Voir
[`security/rapports/RAPPORT_SCAN_DEPENDANCES.md`](security/rapports/RAPPORT_SCAN_DEPENDANCES.md).

L'historique Git distingue les deux états :

- `Version initiale` + `Corpus documentaire fictif…` → **cible vulnérable** (mesure de référence) ;
- `Sécurisation : habilitation documentaire…` → **version corrigée**.

> Les documents confidentiels du dépôt sont **fictifs** (identités, CIN, RIB et
> montants inventés). Aucune clé API réelle n'est versionnée : `.env` est exclu
> par `.gitignore`.

---

## 2. Fonctionnalités par rôle

### 👤 Client
- **Chat avec l'assistant IA** : accueil et présentation des 6 produits CREDIZ, réponses aux questions (taux, documents, délais, éligibilité…) fondées **uniquement** sur la base de connaissances.
- **Constitution guidée du dossier** : l'agent identifie le produit, collecte les informations par étapes (identité → coordonnées → situation professionnelle → situation financière → détails du crédit → véhicule si Crédit Auto/LOA), sans jamais redemander une donnée déjà fournie.
- **Panneau « Dossier en cours »** : progression en temps réel, checklist des champs requis par catégorie, valeurs normalisées, référence de la demande après soumission.
- **Résumé et confirmation explicite** avant soumission, puis **e-mail de confirmation** avec la référence unique (`CRZ-AAAA-NNNNN`) et la liste des justificatifs à préparer.
- **Mes demandes** : consultation des dossiers, statut, commentaires du conseiller, annulation possible tant que le statut est « Soumise ».

### 🧑‍💼 Agent SOFAC (worker)
- File des demandes avec filtres par statut.
- Détail complet du dossier (RIB masqué à l'affichage), indicateurs financiers.
- Décision : *En cours de traitement, Documents en attente, Validée, Rejetée, Annulée*, puis **confirmation finale « Exécutée »** uniquement après validation (EF-21). Chaque changement notifie le client par e-mail.

### 🛠️ Administrateur
- **Gestion des utilisateurs** : création (seul canal d'inscription — pas d'auto-inscription), modification, activation/désactivation, suppression, avec garde-fous (impossible de se désactiver soi-même ou de retirer le dernier admin).
- **Tableau de bord analytique** : volumes, taux d'acceptation, montant validé, demandes par mois/produit/statut, activité du chat sur 14 jours, dernières demandes.
- **Administration RAG** : statistiques d'indexation, réindexation des PDF, test de recherche montrant les passages qui seraient injectés dans le prompt de l'agent.

---

## 3. La couche IA : RAG agentique et tolérance au langage imparfait

### Pipeline RAG
1. **Ingestion** (au démarrage si la base est vide, ou via « Réindexer ») : extraction du texte du PDF (PDFBox) → découpage par section numérotée puis en fragments d'environ 1 100 caractères avec chevauchement → persistance en base (`kb_chunks`).
2. **Vectorisation** : embeddings calculés par lot via une API compatible OpenAI et stockés en JSON. Sans clé d'embeddings, cette étape est simplement ignorée.
3. **Recherche hybride** à chaque message : score = 0,65 × similarité cosinus + 0,35 × score lexical TF-IDF normalisé (repli 100 % lexical si pas d'embeddings). La normalisation (minuscules, suppression des accents) rend la recherche tolérante aux fautes.

### Boucle agentique (`ChatOrchestrator`)
À chaque message client : **percevoir** (récupération des meilleurs passages) → **raisonner** (appel LLM avec persona CREDIZ, contexte documentaire, état du dossier, champs manquants et contrat de sortie JSON strict) → **agir** (extraction structurée, validation serveur, fusion dans l'état, soumission après confirmation) → **répondre** (message + état pour le panneau live).

### Compréhension du langage imparfait (fautes, darija, franco-arabe)
- Le **prompt système** instruit explicitement le modèle avec des exemples : « bghit credit dyal tomobil » → Crédit Auto ; « salaire dyali 8500dh » → `revenuMensuel: 8500`.
- Le LLM **normalise** les valeurs extraites (dates JJ/MM/AAAA, montants en chiffres, téléphone 06/07…), puis le **`ValidationService`** revalide tout côté serveur de façon déterministe : CIN (1-2 lettres + chiffres), mobile 10 chiffres, RIB 24 chiffres, majorité du demandeur, plafonds par produit (500 000 DH personnel, 300 000 DH regroupement, 150 000 DH équipement), durées min/max, « 5 ans » → 60 mois, « 50k » → 50000, +212 → 0…
- En cas de valeur invalide, l'agent signale précisément quoi corriger ; en cas d'ambiguïté, il pose une question de clarification.

### Garde-fous métier
- Aucune décision d'octroi automatisée : l'IA collecte, les humains décident.
- Jamais de taux ni de mensualité inventés : renvoi vers l'étude du dossier et le 0801 00 80 00 (WhatsApp 0664 88 61 11).
- Hors périmètre CREDIZ → recentrage poli.
- **Mécanismes de secours** : sans clé LLM, message explicite + meilleur extrait documentaire ; si l'API échoue, message d'indisponibilité **sans perte des informations déjà saisies** ; sans SMTP, e-mails simulés dans les logs.

---

## 4. Installation et lancement

### Option A — Docker (recommandée)

Prérequis : Docker + Docker Compose.

```bash
cp .env.example .env
# Éditez .env et renseignez au minimum ANTHROPIC_API_KEY
docker compose up --build
```

- Frontend : http://localhost:3000
- API backend : http://localhost:8080
- Au premier démarrage : création du schéma, comptes de démonstration, ingestion du PDF.

### Option B — Manuelle

Prérequis : Java 17, Maven, Node 18+, MySQL 8.

```bash
# 1. Base de données
mysql -u root -p -e "CREATE DATABASE crediz CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"

# 2. Backend
cd backend
export ANTHROPIC_API_KEY=sk-ant-...          # clé du chat IA
export MYSQL_URL="jdbc:mysql://localhost:3306/crediz?createDatabaseIfNotExist=true&serverTimezone=UTC"
export MYSQL_USER=root MYSQL_PASSWORD=votre_mot_de_passe
mvn spring-boot:run

# 3. Frontend (autre terminal) — le proxy Vite redirige /api vers :8080
cd frontend
npm install
npm run dev        # http://localhost:5173
```

### Comptes de démonstration

| Rôle | E-mail | Mot de passe |
|---|---|---|
| Administrateur | `admin@crediz.ma` | `Admin@2026` |
| Agent SOFAC | `agent@crediz.ma` | `Agent@2026` |
| Client | `client@crediz.ma` | `Client@2026` |

### Variables d'environnement

| Variable | Rôle | Obligatoire ? |
|---|---|---|
| `ANTHROPIC_API_KEY` | Clé Claude pour l'agent conversationnel | ✅ pour le chat IA |
| `LLM_PROVIDER` | `anthropic` (défaut) ou `openai` | non |
| `OPENAI_API_KEY` | Clé compatible OpenAI : LLM alternatif **et** embeddings | non (repli lexical) |
| `EMBEDDINGS_API_KEY` / `EMBEDDINGS_MODEL` | Fournisseur d'embeddings dédié | non |
| `MYSQL_URL`, `MYSQL_USER`, `MYSQL_PASSWORD` | Connexion base de données | oui (défauts locaux) |
| `JWT_SECRET` | Secret de signature des jetons (≥ 32 caractères) | ✅ **oui** — plus aucune valeur par défaut |
| `ADMIN_PASSWORD` | Mot de passe initial du compte admin | ✅ **oui** avec Docker Compose |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | SMTP réel | non (e-mails simulés en logs) |
| `RAG_DOCS_DIR` | Dossier des PDF à ingérer | non (`knowledge-base/`) |

> **Changement de comportement (correctif de sécurité SCA-01).** `JWT_SECRET`
> n'a plus de valeur de repli. Si la variable est absente, l'application
> **refuse de démarrer** (`Could not resolve placeholder 'JWT_SECRET'`) au lieu
> de signer silencieusement ses jetons avec une clé que n'importe qui pouvait
> lire dans le dépôt. Il en va de même pour `ADMIN_PASSWORD` sous Docker
> Compose. Renseignez-les dans `.env` avant le premier lancement.

---

## 5. Correspondance avec le cahier des charges (EF-01 → EF-21)

| Exigence | Implémentation |
|---|---|
| EF-01 Accueil et présentation | Message d'accueil automatique à l'ouverture de session (`ChatOrchestrator.GREETING`) |
| EF-02 Identification du produit | Champ `product` du contrat JSON, persisté sur la session |
| EF-03 Infos personnelles (e-mail obligatoire) | Champ `email` dans `BASE_REQUIRED` ; c'est l'adresse de la confirmation |
| EF-04 / EF-05 / EF-06 / EF-07 | Groupes professionnel, financier, crédit, véhicule du `FieldCatalog` (39 champs) |
| EF-08 Compréhension du langage naturel libre | Prompt à exemples darija/franco-arabe + extraction LLM |
| EF-09 Extraction structurée | Objet `fields` du JSON de sortie, fusionné dans l'état de session |
| EF-10 Validation des formats | `ValidationService` (CIN, téléphone, RIB, dates, plafonds, durées) |
| EF-11 Ne pas redemander | « ÉTAT DU DOSSIER » injecté dans le prompt + règle explicite |
| EF-12 Réponses via base de connaissances | Recherche hybride + « CONTEXTE DOCUMENTAIRE » dans le prompt |
| EF-13 Demandes de clarification | Règle du prompt en cas d'ambiguïté ou d'incohérence |
| EF-14 Résumé par catégorie | `action:"confirm"` → résumé groupé + documents + rappel légal |
| EF-15 Confirmation explicite | `action:"submit"` uniquement après accord explicite du client |
| EF-16 Référence unique | `CRZ-AAAA-NNNNN` générée à la soumission |
| EF-17 E-mail avec justificatifs | `MailService.sendSubmissionEmail` + `FieldCatalog.documentsFor` |
| EF-18 Transmission aux workers | Statut `SUBMITTED`, visible dans la file agent |
| EF-19 Consultation par les agents | Liste filtrée + fiche détail complète |
| EF-20 Statuts du dossier | Soumise, En cours, Documents en attente, Validée, Rejetée, Annulée (+ Exécutée) |
| EF-21 Confirmation finale avant exécution | Transition `EXECUTED` verrouillée : possible uniquement depuis `APPROVED` |

Non-fonctionnel : RIB masqué à l'affichage, autorisation par rôles sur toutes les routes, secours si IA indisponible, aucune décision automatisée.

---

## 6. Endpoints principaux de l'API

| Méthode & route | Rôle | Description |
|---|---|---|
| `POST /api/auth/login` | public | Connexion → JWT + profil |
| `GET /api/meta` | connecté | Produits + catalogue des champs |
| `GET /api/chat/current` | CLIENT | Conversation active + état du dossier |
| `POST /api/chat/messages` | CLIENT | Envoi d'un message → réponse IA + état |
| `POST /api/chat/reset` | CLIENT | Nouvelle conversation |
| `GET /api/client/requests` (+ `/{id}`, `/{id}/cancel`) | CLIENT | Suivi et annulation des demandes |
| `GET /api/agent/requests` (+ `/{id}`) | AGENT/ADMIN | File et détail des dossiers |
| `PATCH /api/agent/requests/{id}/decision` | AGENT/ADMIN | Changement de statut + notification |
| `GET/POST/PUT/PATCH/DELETE /api/admin/users…` | ADMIN | Gestion des comptes |
| `GET /api/admin/analytics/overview` | ADMIN | Agrégats du tableau de bord |
| `GET /api/admin/rag/stats`, `POST /api/admin/rag/reindex`, `POST /api/admin/rag/search` | ADMIN | Administration RAG |

---

## 7. Limites connues et évolutions possibles

- **Pas d'upload de pièces jointes** : conformément au périmètre, la liste des justificatifs est communiquée par e-mail ; le dépôt de documents serait une évolution naturelle (stockage objet + statut « Documents en attente »).
- **Pas d'auto-inscription** : choix de conception (comptes créés par l'administrateur uniquement).
- **Index vectoriel en mémoire** : parfaitement adapté au volume actuel (un PDF) ; pour un corpus important, migrer vers pgvector ou Qdrant sans changer l'interface `VectorStoreService`.
- **E-mails simulés par défaut** : brancher un SMTP réel via les variables `SPRING_MAIL_*`.
- Améliorations candidates : streaming des réponses du chat, historique multi-conversations côté client, export CSV des demandes, tests d'intégration bout-en-bout.

---

*Projet de stage — CREDIZ / SOFAC · 2026*
