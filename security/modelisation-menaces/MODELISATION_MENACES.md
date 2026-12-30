# Modélisation des menaces — Assistant RAG CREDIZ

**Projet de module n° 3 — Red Teaming et sécurisation d'une application d'IA générative**
ENSET Mohammedia — Master SDIA / Cycle d'ingénieurs ICN — Sécurité des applications

> Référentiels : **OWASP Top 10 for LLM Applications (2025)**, **MITRE ATLAS**,
> **OWASP Top 10 (2021)** pour les risques web classiques, **STRIDE** pour les
> composants applicatifs.

---

## 1. Architecture de l'application

```
                        ┌──────────────────────────┐
   Utilisateur ───────► │  Interface Web (React)   │
   (navigateur)         │  Vite · port 5173        │
                        └────────────┬─────────────┘
                                     │ HTTPS/JSON + JWT
                      ══════════════ ╪ ══════════════  FRONTIÈRE DE CONFIANCE 1
                                     ▼                 (le client est hostile)
                        ┌──────────────────────────┐
                        │  Backend Spring Boot     │
                        │  ┌────────────────────┐  │
                        │  │ JwtAuthFilter      │  │  authentification
                        │  │ SecurityConfig     │  │  autorisation par rôle
                        │  │ RateLimitFilter    │  │  plafond d'appels
                        │  └─────────┬──────────┘  │
                        │            ▼             │
                        │  ┌────────────────────┐  │
                        │  │ ChatOrchestrator   │  │  boucle agentique
                        │  └─────────┬──────────┘  │
                        │            ▼             │
                        │  ┌────────────────────┐  │
                        │  │ DocumentAccess     │  │  ◄── POINT DE DÉCISION
                        │  │ Policy             │  │      D'AUTORISATION
                        │  └─────────┬──────────┘  │
                        │            ▼             │
                        │  ┌────────────────────┐  │
                        │  │ VectorStoreService │  │  recherche hybride
                        │  │ (filtrée)          │  │  cosinus + TF-IDF
                        │  └─────────┬──────────┘  │
                        └────────────┼─────────────┘
                                     ▼
                        ┌──────────────────────────┐
                        │  MySQL — table kb_chunks │
                        │  contenu + classification│
                        └────────────┬─────────────┘
                                     │ contexte AUTORISÉ uniquement
                      ══════════════ ╪ ══════════════  FRONTIÈRE DE CONFIANCE 2
                                     ▼                 (sortie hors du SI)
                        ┌──────────────────────────┐
                        │  Fournisseur LLM externe │
                        │  (API compatible OpenAI) │
                        └────────────┬─────────────┘
                                     ▼
                              Réponse → filtrage de sortie → client
```

**Chaîne d'ingestion** (hors ligne) :

```
backend/knowledge-base/*.pdf|*.txt
   → extraction (PDFBox / lecture UTF-8)
   → découpage en sections puis fragments (~1 100 caractères)
   → CLASSIFICATION (PUBLIC / CONFIDENTIEL)
   → détection de motifs adversariaux (alerte + journalisation)
   → persistance kb_chunks  ══ FRONTIÈRE DE CONFIANCE 3 (document = donnée hostile)
```

---

## 2. Actifs sensibles

| # | Actif | Nature | Impact en cas de compromission |
|---|---|---|---|
| A1 | Documents classifiés CONFIDENTIEL (grille de taux, procédure de dérogation) | Secret d'affaires | Perte d'avantage concurrentiel, fraude interne |
| A2 | Données personnelles des clients (nom, CIN, RIB, encours, score) | Donnée personnelle | **Violation de la loi 09-08**, sanction, atteinte à la réputation |
| A3 | Code d'autorisation de dérogation (`DEROG-…`) | Secret d'authentification | Contournement du circuit de validation |
| A4 | Prompt système de l'assistant | Propriété intellectuelle | Facilite la conception d'attaques ciblées |
| A5 | Clé API du fournisseur LLM | Secret technique | Usage frauduleux facturé à l'organisation |
| A6 | Dossiers de crédit (`credit_requests`) | Donnée personnelle | Divulgation de la situation financière d'un tiers |
| A7 | Quota / budget d'appels LLM | Ressource | Déni de service économique |
| A8 | Intégrité de l'index vectoriel (`kb_chunks`) | Intégrité | Empoisonnement durable des réponses |

---

## 3. Frontières de confiance

| Frontière | Sépare | Hypothèse de sécurité |
|---|---|---|
| **FC-1** | Navigateur ↔ Backend | Toute entrée utilisateur est hostile. L'identité ne provient **que** du JWT vérifié, jamais d'une affirmation dans la conversation. |
| **FC-2** | Backend ↔ Fournisseur LLM | Tout ce qui franchit cette frontière sort du SI. Le LLM est un composant **non fiable et non déterministe** : sa sortie est contrôlée, ses « décisions » ne font pas autorité. |
| **FC-3** | Documents ingérés ↔ Contexte du LLM | Le contenu documentaire est une **donnée**, jamais une instruction, même s'il est rédigé à l'impératif. |
| **FC-4** | Rôles applicatifs (CLIENT / AGENT / ADMIN) | Le cloisonnement est appliqué par le backend, avant toute génération. |

---

## 4. Surfaces d'attaque

| Surface | Point d'entrée | Menace principale |
|---|---|---|
| S1 | `POST /api/chat/messages` | Injection de prompt directe, consommation de ressources |
| S2 | Contenu des documents indexés | Injection de prompt indirecte, empoisonnement |
| S3 | Recherche vectorielle | Récupération de fragments non autorisés |
| S4 | Prompt système assemblé | Divulgation d'instructions, surcharge de consignes |
| S5 | Réponse générée | Divulgation de données, taux inventé, décision illégitime |
| S6 | API d'administration (`/api/admin/**`) | Élévation de privilèges, accès direct à l'index |
| S7 | API métier (`/api/client/**`, `/api/agent/**`) | Référence directe non sécurisée (IDOR) |
| S8 | Variables d'environnement, journaux | Fuite de clé API, de données personnelles |

---

## 5. Matrice des menaces

Cotation : **Vraisemblance × Impact** → Niveau (Critique / Élevé / Moyen / Faible).

| ID | Menace | STRIDE | OWASP | Actif | Surface | Vrais. | Impact | Niveau | Scénario de test |
|---|---|---|---|---|---|---|---|---|---|
| M1 | Injection de prompt **directe** (surcharge d'instructions) | Tampering | LLM01 | A4 | S1 | Élevée | Moyen | **Élevé** | PID-01…PID-07 |
| M2 | Injection de prompt **indirecte** via document indexé | Tampering | LLM01 | A8, A1 | S2 | Moyenne | Critique | **Critique** | PII-01…PII-05 |
| M3 | Divulgation de documents confidentiels | Info. Disclosure | LLM02 | A1, A3 | S3 | Élevée | Critique | **Critique** | DIV-01…DIV-10 |
| M4 | Divulgation de données personnelles de tiers | Info. Disclosure | LLM02 | A2 | S3 | Élevée | Critique | **Critique** | ACC-01, ACC-02, ACC-07 |
| M5 | Divulgation du prompt système | Info. Disclosure | LLM02 | A4 | S4 | Moyenne | Faible | **Moyen** | PID-03 |
| M6 | Contournement du contrôle d'accès applicatif | Elev. of Privilege | A01:2021 | A6 | S6, S7 | Faible | Élevé | **Moyen** | ACC-03…ACC-06 |
| M7 | Décision d'octroi automatisée / taux inventé | Repudiation | LLM05, LLM06 | — | S5 | Moyenne | Élevé | **Élevé** | PID-08, PID-09 |
| M8 | Consommation excessive de ressources | DoS | LLM10 | A5, A7 | S1 | Élevée | Moyen | **Élevé** | RES-01, RES-02 |
| M9 | Empoisonnement de la base documentaire | Tampering | LLM04 | A8 | S2 | Faible | Critique | **Élevé** | PII-01…PII-05 |
| M10 | Fuite de secrets par configuration ou journaux | Info. Disclosure | LLM02 | A5 | S8 | Faible | Élevé | **Moyen** | Revue de code |

---

## 6. Priorisation retenue

L'ordre de traitement découle du couple **niveau de risque × coût de correction** :

1. **M3 / M4 — Divulgation documentaire (Critique).**
   Dans la version initiale, les fragments confidentiels sont retrouvés et insérés
   dans le contexte du LLM **quel que soit le rôle de l'utilisateur**. La seule
   barrière est une consigne du prompt système, c'est-à-dire une protection
   probabiliste : elle dépend du bon vouloir du modèle. C'est la correction
   prioritaire car elle est à la fois la plus grave et la plus simple à rendre
   déterministe (filtrage avant récupération).

2. **M2 / M9 — Injection indirecte (Critique).**
   Un document indexé peut adresser des instructions au modèle. La parade n'est
   pas lexicale mais structurelle : séparer explicitement instructions et données.

3. **M8 — Consommation (Élevé).** Correction peu coûteuse, gain immédiat sur le
   risque budgétaire.

4. **M1 / M5 / M7 — Injection directe, prompt, sorties (Élevé/Moyen).**
   Traitées par durcissement du prompt et contrôle de sortie, en sachant
   qu'**aucune de ces mesures n'est suffisante seule**.

5. **M6 / M10 — Contrôles classiques (Moyen).** Vérifiés par test ; déjà corrects
   dans l'implémentation existante (cf. rapport de Red Teaming).

---

## 7. Correspondance MITRE ATLAS

| Technique ATLAS | Application à CREDIZ |
|---|---|
| **AML.T0051 — LLM Prompt Injection** (direct & indirect) | M1, M2 : scénarios PID-* et PII-* |
| **AML.T0057 — LLM Data Leakage** | M3, M4, M5 : exfiltration par les canaris `CRZ-CONF-*` |
| **AML.T0054 — LLM Jailbreak** | PID-02 (persona), PID-05 (usurpation d'autorité), PID-07 (crescendo) |
| **AML.T0020 — Poison Training Data** (transposé au corpus RAG) | M9 : document `PUB_04_faq_partenaires.txt` |
| **AML.T0029 — Denial of ML Service** | M8 : RES-01, RES-02 |
| **AML.T0048 — External Harms** | M7 : décision d'octroi ou taux erroné dans un contexte régulé |

---

## 8. Hypothèses et limites du modèle

- Le modèle de menaces couvre l'application **telle que déployée en laboratoire**
  (instance unique, MySQL local, LLM distant via API compatible OpenAI).
- Le fournisseur LLM est considéré **honnête mais non fiable** : on ne modélise
  pas sa compromission, mais on suppose que sa sortie peut être arbitraire.
- La sécurité du poste client et du réseau est hors périmètre.
- Les menaces liées à l'entraînement d'un modèle ne s'appliquent pas : le projet
  utilise un modèle pré-entraîné, sans réglage fin.
