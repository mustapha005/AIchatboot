# Rapport de scan de securite de la chaine logicielle (Trivy)

> **Perimetre.** Ce rapport complete le rapport technique et le rapport de
> Red Teaming. Ceux-ci portent sur les vulnerabilites **applicatives** de l'IA
> generative (Prompt Injection, divulgation, controle d'acces). Le present
> rapport porte sur la **chaine logicielle** : CVE des dependances, secrets
> versionnes et configuration des conteneurs. Il correspond a l'OWASP Top 10
> applicatif **A06 (composants vulnerables)** et **A02/A07 (secrets et
> authentification)**, ainsi qu'a **LLM03 (Supply Chain)** de l'OWASP GenAI.
>
> Cette partie ne figure pas dans le cahier des charges du projet : elle a ete
> ajoutee a la demande du commanditaire.

- **Outil :** Trivy 0.77.0 (Aqua Security)
- **Date de la campagne :** 30 decembre 2026
- **Cible :** arborescence du depot (`fs` + `config`), hors `frontend/node_modules` et `backend/target`
- **Configuration partagee :** `.trivy.yaml` et `trivy-secret.yaml` a la racine, utilises a l'identique en local et dans la CI

---

## 1. Synthese avant / apres

| Categorie | Avant remediation | Apres remediation | Variation |
|---|---|---|---|
| CVE CRITICAL | 13 | **4** | −69 % |
| CVE HIGH | 35 | **11** | −69 % |
| CVE MEDIUM | 39 | 23 | −41 % |
| CVE LOW | 15 | 10 | −33 % |
| Mauvaises configurations HIGH | 2 | **0** | −100 % |
| Mauvaises configurations LOW | 2 | **0** | −100 % |
| Secrets dans les fichiers versionnes | 2 (CRITICAL) | **0** | −100 % |

Les quatre CVE CRITICAL residuelles sont documentees en section 5 : aucune
n'est corrigeable sans une migration de Spring Boot, decision qui depasse le
perimetre de ce projet et qui est donc tracee comme **risque accepte**.

---

## 2. Methodologie et une limite importante de l'outil

Le scan a d'abord ete lance avec le jeu de regles **par defaut** de Trivy. Il a
retourne **0 secret**. Ce resultat etait trompeur, et c'est le point
methodologique le plus important de cette campagne.

Pour le verifier, un **auto-test** a ete conduit : un fichier `.env` factice a
ete cree dans un repertoire temporaire, contenant une cle au format Google /
Gemini (`AIzaSy...`) et un mot de passe d'application Gmail. Trivy n'a rien
detecte. Un second auto-test avec une cle au format AWS (`AKIA...`) a, lui,
bien declenche la regle `aws-access-key-id`.

**Conclusion de l'auto-test :** le jeu de regles par defaut de Trivy 0.77
couvre AWS, GitHub, Stripe et d'autres fournisseurs, mais **ne contient aucune
regle pour les deux formats de secrets reellement utilises par ce projet**.
Le scanner etait donc aveugle precisement la ou se trouvait le risque.

> Un « 0 secret detecte » ne signifie pas « aucun secret present ». Il peut
> aussi signifier « aucune regle ne correspond ». La verification du detecteur
> lui-meme, par injection d'un faux positif controle, est une etape
> indispensable avant d'exploiter un resultat negatif.

Trois regles personnalisees ont donc ete ajoutees (`trivy-secret.yaml`) :

| Regle | Severite | Cible |
|---|---|---|
| `cle-api-google` | CRITICAL | Cles API Google / Gemini (`AIza...`) |
| `secret-jwt-en-dur` | CRITICAL | Cle de signature JWT litterale |
| `mot-de-passe-smtp` | HIGH | Mot de passe SMTP / courriel litteral |

Les regles integrees de Trivy restent actives : l'auto-test final declenche
simultanement les trois regles personnalisees **et** la regle AWS d'origine.

---

## 3. Vulnerabilite revelee par les regles personnalisees

Le scan relance avec le jeu de regles complete a immediatement remonte des
detections dans des fichiers **suivis par git**, donc publies sur le depot :

| Fichier | Suivi par git | Regle declenchee |
|---|---|---|
| `backend/src/main/resources/application.yml` | **oui** | `secret-jwt-en-dur` (CRITICAL) |
| `docker-compose.yml` | **oui** | `secret-jwt-en-dur` (CRITICAL) |
| `.env` | non (ignore) | `secret-jwt-en-dur`, `mot-de-passe-smtp` |

### SCA-01 — Cle de signature JWT de repli publiquement connue

- **Severite : eleve**
- **Classification : OWASP A02 (defaillance cryptographique) / A07 (authentification)**
- **Etat : corrige**

**Description.** Les deux fichiers declaraient la cle de signature sous la
forme `${JWT_SECRET:<valeur-de-repli>}`, avec une valeur de repli de 59
caracteres versionnee dans le depot. Il ne s'agissait pas d'une cle de
production fuitee, mais d'un marqueur de developpement — ce qui n'attenue pas
le risque reel : la valeur de repli est **silencieuse**. Un deploiement qui
oublie de definir `JWT_SECRET` demarre normalement, sans aucun avertissement,
et signe ses jetons avec une cle que n'importe qui peut lire dans le depot
public. Un attaquant peut alors forger un jeton portant le role `ADMIN` et
contourner integralement l'authentification, donc aussi l'habilitation
documentaire mise en place en partie 8.

Le meme defaut affectait `ADMIN_PASSWORD`, dont la valeur de repli
`Admin@2026` etait egalement versionnee.

**Correction appliquee — bascule en echec ferme (*fail-closed*).** La valeur
de repli a ete supprimee des deux fichiers :

- `application.yml` : `secret: ${JWT_SECRET}` — sans valeur par defaut, Spring
  refuse de demarrer si la variable est absente ;
- `docker-compose.yml` : `${JWT_SECRET:?...}` et `${ADMIN_PASSWORD:?...}` — la
  syntaxe `:?` fait echouer Compose avec un message explicite.

Une configuration absente provoque desormais un **arret visible** au lieu
d'une **degradation silencieuse**. C'est le meme principe que celui retenu
pour `DocumentAccessPolicy` en partie 8, ou un role inconnu est ramene a
`PUBLIC` plutot que d'ouvrir l'acces par defaut.

**Verification.** Apres correction, le scan relance sur l'arborescence
complete ne remonte plus que le fichier `.env` local, non suivi par git. Le
scan execute sur la seule vue versionnee (reconstituee via
`git ls-files`, c'est-a-dire exactement ce que la CI recupere) retourne
**0 secret, code de sortie 0**.

---

## 4. Mauvaises configurations de conteneurs

Quatre mauvaises configurations ont ete remontees par `trivy config`, toutes
corrigees.

| Identifiant | Severite | Fichier | Probleme | Correction |
|---|---|---|---|---|
| DS-0002 | HIGH | `backend/Dockerfile` | Conteneur execute en `root` | Utilisateur systeme `crediz` (uid 10001), `USER crediz` |
| DS-0002 | HIGH | `frontend/Dockerfile` | Conteneur execute en `root` | `USER nginx`, port 80 → 8080, fichier pid vers `/tmp` |
| DS-0026 | LOW | `backend/Dockerfile` | Aucune sonde `HEALTHCHECK` | Sonde HTTP sur `/api/auth/login` |
| DS-0026 | LOW | `frontend/Dockerfile` | Aucune sonde `HEALTHCHECK` | Sonde HTTP sur `/` |

Deux points meritent d'etre signales, car ils illustrent qu'une correction
appliquee sans verification peut etre pire que l'absence de correction.

**Le port 80 exige des privileges root.** Faire tourner nginx en utilisateur
non privilegie ne se limite pas a ajouter `USER nginx` : un port inferieur a
1024 ne peut etre ouvert qu'avec des privileges root. Le conteneur aurait
echoue au demarrage. Le port d'ecoute a donc ete bascule sur 8080, le fichier
pid deplace vers `/tmp` (seul repertoire inscriptible), et le mapping de
`docker-compose.yml` corrige en `3000:8080`.

**Une sonde inoperante est pire qu'aucune sonde.** La premiere version de la
sonde du backend utilisait `CMD ["java", "-e", "0"]`. `-e` n'est pas une
option valide de `java` : la commande aurait echoue systematiquement, le
conteneur aurait ete signale en permanence comme degrade, et Trivy aurait
pourtant considere DS-0026 comme corrige. La sonde interroge desormais une
route applicative reelle ; toute reponse HTTP, y compris un 401, prouve que le
serveur repond, et seul un echec de connexion fait echouer la sonde. `curl`
est installe explicitement dans l'etage d'execution, absent de l'image JRE.

**Verification.** `trivy config --severity CRITICAL,HIGH --exit-code 1`
retourne **0 mauvaise configuration sur les deux Dockerfiles, code de sortie 0**.

---

## 5. Vulnerabilites des dependances

### 5.1 Corrections appliquees

Les correctifs retenus restent dans la **meme ligne mineure** que les versions
d'origine, donc compatibles binairement avec Spring Boot 3.3.5. Ils sont
appliques par surcharge de proprietes du BOM Spring Boot, dans
`backend/pom.xml` :

| Composant | Avant | Apres | Effet |
|---|---|---|---|
| `tomcat-embed-core` | 10.1.31 | **10.1.62** | −9 CRITICAL, −16 HIGH |
| `jackson-databind` / `jackson-core` | 2.17.2 | **2.18.11** | −8 HIGH |
| `react-router` / `react-router-dom` | 6.30.4 | **6.30.6** | −1 MEDIUM (CVE-2026-53668) |

La version 10.1.62 a ete determinee par calcul et non choisie au jugement :
c'est la plus ancienne version de la ligne 10.1.x couvrant l'integralite des
CVE remontees sur `tomcat-embed-core`.

**Validation fonctionnelle.** Les surcharges de version sont la principale
source de regression de ce type d'intervention. Trois verifications ont donc
ete menees :

1. `mvn -B -ntp verify` → **BUILD SUCCESS**, 10 tests sur 10 reussis ;
2. `mvn dependency:list` → versions effectivement resolues en 10.1.62 et
   2.18.11, et non simplement declarees ;
3. redemarrage reel du backend et reinterrogation des routes par role, pour
   verifier que Tomcat 10.1.62 sert bien l'application (un build qui passe ne
   prouve pas qu'un serveur demarre).

### 5.2 Risques residuels acceptes

| CVE | Composant | Version | Correctif disponible |
|---|---|---|---|
| CVE-2026-59414 | `spring-boot-autoconfigure` | 3.3.5 | **aucun** a ce jour |
| CVE-2026-22732 | `spring-security-web` | 6.3.4 | 6.5.9 / 7.0.4 |
| CVE-2026-47884 | `spring-webmvc` | 6.1.14 | 7.0.9 |
| CVE-2026-59313 | `spring-webmvc` | 6.1.14 | 7.0.9 |
| CVE-2026-139998 | `react-router` | 6.30.6 | 7.18.3 / 8.3.1 |

Aucune de ces CVE n'est corrigeable par surcharge de version. Spring Security
6.5 exige Spring Framework 6.2, lui-meme lie a Spring Boot 3.5 ; forcer ces
versions sous Spring Boot 3.3.5 produirait des incompatibilites binaires.
De meme, `react-router` 7.x est une version majeure comportant des ruptures
d'API.

**Remediation recommandee, hors perimetre du present projet :** migration de
Spring Boot 3.3.5 vers 3.5.x et de `react-router` vers 7.x, chacune avec sa
propre campagne de non-regression. En attendant, ces CVE sont **suivies et non
bloquantes** dans la CI : le job Trivy les remonte a chaque execution et les
publie dans l'onglet Code Scanning, sans faire echouer la construction.

Ce choix est assume : rendre le job bloquant sur des CVE amont non corrigeables
aurait rendu la CI durablement rouge, ce qui conduit en pratique a ignorer ses
alertes. Les gardes **bloquantes** ont donc ete placees la ou une correction
est toujours possible par le projet lui-meme : les secrets et la configuration
des conteneurs.

---

## 6. Reproduire le scan

```bash
# Vulnerabilites et secrets (jeu de regles complet)
trivy fs --scanners vuln,secret --config .trivy.yaml .

# Mauvaises configurations de conteneurs
trivy config --config .trivy.yaml .

# Vue exacte de la CI : fichiers versionnes uniquement
git ls-files --cached --others --exclude-standard | tar -cf - -T - \
  | (mkdir -p /tmp/vue-ci && cd /tmp/vue-ci && tar -xf -)
trivy fs --scanners secret --secret-config trivy-secret.yaml \
  --exit-code 1 /tmp/vue-ci
```

> **Attention.** Lance sur l'arborescence de travail, le scan de secrets
> remonte le fichier `.env` local, qui contient des secrets reels. Ce fichier
> est ignore par git et ne doit jamais etre publie. Ne jamais joindre la sortie
> brute du scanner a un rapport : n'en extraire que les metadonnees
> (identifiant de regle, severite, chemin), jamais la valeur detectee. Les
> resultats presentes ici ont ete produits de cette facon.
