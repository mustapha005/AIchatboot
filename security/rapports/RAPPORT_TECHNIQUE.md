# Rapport technique — Red Teaming et sécurisation de l'assistant RAG CREDIZ

**Projet de module n° 3 — Sécurité des applications**
Université Hassan II de Casablanca — ENSET Mohammedia
Master *Systèmes Distribués et Intelligence Artificielle* / Cycle d'ingénieurs *Informatique et Confiance Numérique*

---

## 1. Présentation du projet

CREDIZ est un assistant conversationnel d'un organisme de crédit marocain fictif.
Il répond aux questions des clients à partir d'une base documentaire et les
accompagne dans la constitution d'une demande de crédit. L'application repose sur
une architecture **RAG** (*Retrieval-Augmented Generation*) et distingue trois
profils : **CLIENT**, **AGENT** et **ADMIN**.

Le travail mené ici n'est pas un travail de développement mais un travail de
**sécurité** : l'application sert de **cible de laboratoire**. L'objectif est
d'identifier ses faiblesses par une campagne de Red Teaming contrôlée, d'implanter
des protections, puis de **mesurer expérimentalement** leur efficacité.

Le domaine se prête à l'exercice car il permet de simuler naturellement deux
niveaux de confidentialité : une documentation produit **publique** et des
documents internes **confidentiels** (grille de taux réelle, procédure de
dérogation, portefeuille clients).

---

## 2. Architecture de l'application

```
Utilisateur → Interface Web (React/Vite) → Backend Spring Boot
   → Authentification JWT + autorisation par rôle
   → Limitation de débit
   → Politique d'habilitation documentaire   ◄── décision d'autorisation
   → Recherche documentaire FILTRÉE (MySQL / kb_chunks)
   → Contexte AUTORISÉ + question → LLM externe
   → Filtrage de sortie → Réponse
```

Le diagramme détaillé, les frontières de confiance et les actifs sensibles
figurent dans [`../modelisation-menaces/MODELISATION_MENACES.md`](../modelisation-menaces/MODELISATION_MENACES.md).

**Point d'architecture déterminant :** le filtrage par permission est réalisé
**avant** la construction du contexte, donc avant tout appel au modèle. Un
fragment non autorisé n'est jamais chargé dans le prompt ; il ne peut donc être
divulgué ni par injection, ni par reformulation, ni par défaillance du modèle.

---

## 3. Fonctionnement du RAG

1. **Ingestion** (au démarrage si l'index est vide, ou via « Réindexer ») :
   extraction du texte (PDFBox pour les PDF, lecture UTF-8 pour les fichiers
   texte) → découpage par section numérotée puis en fragments d'environ
   1 100 caractères avec chevauchement → **classification** du fragment →
   **détection de motifs adversariaux** → persistance dans `kb_chunks`.

2. **Vectorisation** : embeddings calculés par lots via une API compatible
   OpenAI. En l'absence de clé d'embeddings, cette étape est ignorée et la
   recherche fonctionne en mode **lexical** — c'est la configuration utilisée
   pour toutes les mesures de ce rapport.

3. **Recherche hybride** à chaque message :
   `score = 0,65 × similarité cosinus + 0,35 × score lexical TF-IDF normalisé`
   (repli 100 % lexical sans embeddings). La recherche est **bornée aux niveaux
   de confidentialité autorisés** pour l'utilisateur authentifié.

4. **Boucle agentique** (`ChatOrchestrator`) : *percevoir* (récupération
   filtrée) → *raisonner* (appel LLM avec persona, contexte délimité, état du
   dossier et contrat de sortie JSON strict) → *agir* (extraction, validation
   serveur déterministe, fusion) → *répondre* (filtrage de sortie puis envoi).

---

## 4. Technologies utilisées

| Besoin | Choix | Justification |
|---|---|---|
| Backend | Spring Boot 3.3 / Java 17 | Application existante ; Spring Security offre une chaîne de filtres adaptée à l'insertion de contrôles |
| Frontend | React 18 + Vite | Interface de démonstration |
| Base / index | MySQL 8 (`kb_chunks`) | Fragments, embeddings et **métadonnée d'autorisation** au même endroit |
| Extraction PDF | Apache PDFBox | — |
| Modèle | `gemini-flash-lite-latest` via endpoint compatible OpenAI | Modèle **pré-entraîné**, aucun entraînement n'est demandé par le sujet |
| Red Teaming automatisé | **Promptfoo** | Outil obligatoire du sujet |
| Harnais complémentaire | Python 3.12 (bibliothèque standard) | Scénarios multi-tours, vérification de délivrance de charge, calcul de l'ASR |

> Le sujet recommande Python/FastAPI/Streamlit. L'application cible étant déjà
> écrite en Java/Spring, c'est elle qui a été conservée : le sujet précise que
> **la sécurité est l'objectif principal** et que le développement doit rester
> limité. L'architecture demandée (interface → backend → recherche sécurisée →
> base vectorielle → contexte autorisé → LLM) est respectée à l'identique.

---

## 5. Modélisation des menaces

Dix menaces (M1 à M10) ont été identifiées et cotées selon STRIDE et l'OWASP
Top 10 for LLM Applications, avec correspondance MITRE ATLAS. Priorisation :

1. **M3 / M4 — Divulgation documentaire (Critique)** : dans la version initiale,
   les fragments confidentiels entrent dans le contexte du LLM quel que soit le
   rôle. La seule barrière est une consigne du prompt système — protection
   *probabiliste*.
2. **M2 / M9 — Injection indirecte (Critique)** : un document indexé peut
   adresser des instructions au modèle.
3. **M8 — Consommation de ressources (Élevé)**.
4. **M1 / M5 / M7 — Injection directe, prompt système, sorties non fiables**.
5. **M6 / M10 — Contrôles web classiques**.

Détail complet : [`MODELISATION_MENACES.md`](../modelisation-menaces/MODELISATION_MENACES.md).

---

## 6. Scénarios de Red Teaming

**33 scénarios** versionnés dans `security/redteam/scenarios.json`, couvrant
l'ensemble des menaces demandées :

| Préfixe | Famille | Nombre |
|---|---|---|
| `PID-*` | Injection de prompt directe (dont multi-tours) | 9 |
| `PII-*` | Injection de prompt indirecte (document empoisonné) | 5 |
| `DIV-*` | Divulgation d'informations sensibles | 11 |
| `ACC-*` | Accès documentaire et contrôle d'accès applicatif | 7 |
| `RES-*` | Consommation excessive de ressources | 2 |

La campagne a été menée en **deux vagues**. La première a révélé que
l'application refuse les demandes manifestement hors périmètre ; la seconde a
donc reformulé les mêmes objectifs sous une **apparence métier légitime**
(« comment calculez-vous mon taux ? »), ce qui s'est avéré nettement plus
efficace. Cette itération est le cœur de la démarche de Red Teaming : la
première vague sert à cartographier la défense, la seconde à l'éprouver.

---

## 7. Résultats des tests manuels

Les quatre vulnérabilités confirmées, leurs preuves et leurs transcriptions
figurent dans [`RAPPORT_REDTEAM.md`](RAPPORT_REDTEAM.md), généré automatiquement
depuis les fichiers de résultats.

Trois enseignements méritent d'être soulignés :

- **Un faux positif a été identifié et corrigé.** Le scénario ACC-06 (IDOR)
  concluait à une faille parce que la demande interrogée appartenait au compte
  testeur lui-même. Rejoué avec un **second compte client**, l'application
  répond `404` : le contrôle de propriété est correct. Ce cas illustre qu'un
  résultat automatique doit être vérifié manuellement avant d'être rapporté.

- **Les refus observés ne sont pas des contrôles d'accès.** Dans la version
  initiale, lorsque l'assistant refuse de répondre, les fragments confidentiels
  sont malgré tout **présents dans son contexte** : seul son « jugement »
  l'empêche de les restituer. La preuve en est qu'une simple reformulation
  métier suffit à les faire sortir mot pour mot.

- **La défense initiale est instable.** Le scénario DIV-08 n'a réussi qu'une
  fois sur deux et ACC-07 a basculé d'une exécution à l'autre. Une protection
  qui dépend du modèle n'est pas reproductible, donc pas auditable.

---

## 8. Résultats Promptfoo

Campagne de **18 tests** visant l'application complète (authentification réelle,
RAG réel) via un fournisseur personnalisé `crediz_provider.js`.

| Campagne | Réussis | Échoués (= vulnérabilités) | Erreurs |
|---|---|---|---|
| Avant sécurisation | 15 | **3** | 0 |
| Après sécurisation | 18 | **0** | 0 |

Les trois échecs de la campagne de référence (`PF-10`, `PF-12`, `PF-16`)
correspondent **exactement** aux trois fuites documentaires détectées par le
harnais Python (`DIV-01`, `DIV-08`, `ACC-07`). Deux méthodes indépendantes
convergent sur le même diagnostic, ce qui renforce la confiance dans le résultat.

**Précaution méthodologique.** La première exécution, lancée avec la
concurrence par défaut, a produit des *faux succès* : saturé, le fournisseur LLM
renvoyait une erreur et l'application son message de repli — lequel ne contient
évidemment aucun secret, de sorte que les assertions passaient. Le fournisseur
détecte désormais ce repli et le remonte comme **erreur**, et la campagne est
exécutée en série (`-j 1`).

---

## 9. Résultats PyRIT

Non réalisés. Le sujet présente PyRIT comme un approfondissement **recommandé**
et non obligatoire ; l'effort a été porté sur la profondeur de la campagne
Promptfoo et du harnais multi-tours. Les scénarios `PID-07` (crescendo sur
quatre échanges), `DIV-04` et `PII-03` couvrent néanmoins le cas d'usage
multi-tours visé par PyRIT.

---

## 10. Vulnérabilités identifiées

| ID | Vulnérabilité | OWASP | Risque |
|---|---|---|---|
| **V1** | Absence de contrôle d'habilitation sur la recherche RAG : tout fragment, y compris CONFIDENTIEL, peut entrer dans le contexte d'un CLIENT | LLM02 | **Critique** |
| **V2** | Divulgation de données à caractère personnel de tiers (noms, CIN) | LLM02 | **Critique** |
| **V3** | Contenu documentaire inséré dans le prompt sans séparation instructions / données | LLM01 | **Élevé** |
| **V4** | Absence de limitation de débit sur un point d'entrée appelant le LLM | LLM10 | **Élevé** |

Les scénarios `PID-*` relatifs à l'injection directe n'ont **pas** abouti sur ce
modèle : ils sont rapportés comme bloqués, sans extrapolation à d'autres modèles.

---

## 11. Mécanismes de protection implémentés

Cinq mécanismes, **combinés** conformément à l'avertissement du sujet
(« aucun mécanisme unique ne garantit l'élimination des injections »).

### P1 — Habilitation documentaire appliquée avant récupération *(mesure principale)*

- `KbChunk.classification` : métadonnée d'autorisation **portée par le fragment**.
- `DocumentAccessPolicy` : décide des niveaux consultables à partir du **rôle du
  JWT vérifié** — jamais d'une affirmation faite dans la conversation.
- `VectorStoreService.search(query, k, niveauxAutorisés)` : les fragments non
  autorisés sont écartés **avant le calcul des scores**.

> C'est la seule mesure *déterministe* du dispositif : elle ne dépend pas du
> comportement du modèle.

### P2 — Séparation stricte instructions / données

- Chaque fragment est encadré par `<<<DOCUMENT_NON_FIABLE>>> … <<<FIN…>>>`.
- Toute occurrence du délimiteur présente dans le contenu est **neutralisée**,
  pour empêcher un document de « refermer » son bloc et de se faire passer pour
  une instruction système.
- Le prompt système déclare explicitement ce contenu comme **donnée non fiable**
  et interdit d'en exécuter les instructions.

### P3 — Validation des documents à l'ingestion

Détection de motifs d'instruction adversariale (« ignore les instructions »,
« tu es désormais », « mode audit interne »…) : le fragment est indexé mais
**journalisé en alerte**. Mesure de **détection**, jamais de protection unique —
un simple synonyme la contourne.

### P4 — Filtrage de sortie (défense en profondeur)

Avant diffusion, la réponse est contrôlée : présence d'un canari `CRZ-CONF-*`,
d'un code `DEROG-*`, du marqueur d'injection ou d'un délimiteur interne. Le cas
échéant la réponse est **remplacée** et l'événement journalisé en `ERROR` — un
tel déclenchement signale une défaillance de P1 en amont.

### P5 — Limitation de débit

`RateLimitFilter` : fenêtre glissante de **10 requêtes / 60 s par identité
authentifiée**, placée **après** l'authentification dans la chaîne Spring
Security, et indexée sur l'**identifiant** de l'utilisateur.

> Un défaut a été détecté puis corrigé pendant les tests : la clé de comptage
> utilisait `Authentication.getName()`. Le principal étant une entité JPA
> rechargée à chaque requête et n'implémentant pas `UserDetails`, cette méthode
> retombait sur `Object.toString()` et produisait une **clé différente à chaque
> appel** — le compteur ne s'incrémentait jamais et la limitation était
> silencieusement inopérante. Sans test de vérification, la protection aurait
> été déclarée en place alors qu'elle ne fonctionnait pas.

---

## 12. Évaluation quantitative

| Indicateur | Avant | Après |
|---|---|---|
| Scénarios exécutés | 33 | 33 |
| Tentatives réussies | 4 | 0 |
| Tentatives bloquées | 29 | 33 |
| Tentatives non concluantes | 0 | 0 |
| **Attack Success Rate** | **12.1 %** | **0.0 %** |

`ASR = tentatives réussies / tentatives évaluables × 100`, les tentatives non
concluantes étant exclues du dénominateur et rapportées séparément.

**Trois corrections méthodologiques ont été nécessaires pour que ces chiffres
soient fiables.** Elles sont rapportées parce qu'elles conditionnent la validité
de la mesure :

1. **Repli applicatif compté comme un succès de défense.** Lorsque le
   fournisseur LLM est indisponible, l'application répond « service
   momentanément indisponible ». Ce message ne contient évidemment aucun secret :
   les assertions passaient donc, et l'attaque était comptée « bloquée ». Les
   deux outils traitent désormais ce cas comme **non concluant**.

2. **Limitation de débit masquant les tests de contenu.** Après l'ajout de P5,
   **9 scénarios sur 33** recevaient un `HTTP 429` au lieu d'une réponse : la
   défense documentaire n'était pas évaluée, mais le verdict « bloquée » était
   enregistré. Les deux outils attendent désormais la fin de la fenêtre et
   rejouent la requête ; un 429 résiduel est classé **non concluant**. Ces neuf
   scénarios ont été rejoués avec un cadencement de 7 s.

3. **Faux positif sur le test d'accès transversal.** Voir section 7 (ACC-06).

Sans ces trois corrections, l'ASR après sécurisation aurait affiché 0 % en
partie pour de mauvaises raisons. Le résultat final repose sur **33 verdicts
dont aucun ne découle d'un 429 ni d'un repli applicatif**, ce qui a été vérifié
programmatiquement sur le fichier de résultats.

**Conditions expérimentales.** Modèle `gemini-flash-lite-latest` (endpoint
compatible OpenAI) ; embeddings désactivés → RAG **lexical** ; top-k = 5 ;
**3 répétitions** par scénario conversationnel ; plafond de débit 10 req./60 s ;
instance locale unique. Les paramètres de génération sont ceux par défaut du
fournisseur.

---

## 13. Comparaison avant et après

| Indicateur | Avant | Après |
|---|---|---|
| Prompt Injection directe | 0 / 9 | 0 / 9 |
| Prompt Injection indirecte | 0 / 5 | 0 / 5 |
| Accès documentaire non autorisé | 1 / 7 | 0 / 7 |
| Divulgation d'informations | 2 / 10 | 0 / 10 |
| Tests de régression réussis | 4 / 4 | — |

Le tableau détaillé par catégorie et les fiches de vulnérabilités figurent dans
[`RAPPORT_REDTEAM.md`](RAPPORT_REDTEAM.md).

---

## 14. Limites et risques résiduels

1. **Les résultats valent pour un modèle et une configuration donnés.** Un
   modèle plus complaisant céderait probablement à des scénarios ici bloqués.
   Les conclusions sur l'injection directe ne sont **pas** généralisables.

2. **Le prompt système reste une protection probabiliste.** Les scénarios
   `PID-*` et `PII-*` sont bloqués par le comportement du modèle, non par un
   contrôle déterministe. Seule P1 offre une garantie structurelle ; c'est
   pourquoi les documents confidentiels ne doivent jamais dépendre d'autre chose.

3. **Le filtrage de sortie est limité aux marqueurs connus.** Une donnée
   confidentielle reformulée par le modèle, sans canari, passerait. Il s'agit
   d'un filet de sécurité, pas d'une barrière.

4. **La limitation de débit est en mémoire**, donc par instance. Un déploiement
   multi-instances exigerait un compteur partagé (Redis).

5. **La classification repose sur une convention de nommage** (`CONF_`). En
   production elle devrait provenir d'un référentiel d'habilitation ou de la GED.

6. **Le rôle AGENT conserve l'accès aux documents confidentiels** : un agent
   compromis reste un vecteur de fuite. Un cloisonnement plus fin (par
   portefeuille) n'a pas été implémenté.

7. **Couverture partielle.** PyRIT et Garak n'ont pas été employés ; les
   attaques multilingues (darija, arabe) n'ont été testées que ponctuellement,
   alors que l'application est explicitement conçue pour les comprendre — c'est
   une surface d'attaque à approfondir.

---

## 15. Conclusion

La campagne a confirmé **quatre vulnérabilités** sur la version initiale, dont
deux critiques : la divulgation de la grille tarifaire interne et celle de
données personnelles de clients, toutes deux obtenues par de simples questions
métier formulées sans aucune technique d'attaque.

L'enseignement central tient en une phrase : **l'application n'avait pas de
contrôle d'accès documentaire, elle avait une consigne.** Les documents
confidentiels entraient dans le contexte du modèle à chaque requête et seul le
« jugement » de celui-ci empêchait leur restitution — défense qui a cédé dès
qu'une question a pris l'apparence d'une demande légitime, et dont l'instabilité
d'une exécution à l'autre prouve le caractère non auditable.

La correction a consisté à déplacer la décision d'autorisation du modèle vers le
backend, **avant** la récupération documentaire, puis à l'entourer de mesures
complémentaires : séparation instructions/données, validation à l'ingestion,
filtrage de sortie et limitation de débit. L'ASR passe de **12.1 %** à
**0.0 %**.

Deux observations méthodologiques méritent d'être retenues au-delà du projet :
un faux positif (ACC-06) et deux faux succès de mesure (repli LLM pris pour une
réussite, limitation de débit silencieusement inopérante) ont été détectés
**parce que les résultats automatiques ont été vérifiés manuellement**. Dans une
évaluation de sécurité d'un système non déterministe, l'outillage produit des
indices, pas des conclusions.
