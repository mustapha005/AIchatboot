#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Genere le rapport de Red Teaming (Markdown) a partir des resultats JSON des
deux campagnes. Les chiffres du rapport proviennent donc directement des
mesures : aucune valeur n'est recopiee a la main.

Usage :  python generer_rapport.py
Sortie :  ../rapports/RAPPORT_REDTEAM.md
"""
import json, io, os, datetime

ICI = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(ICI, "resultats")
SORTIE = os.path.join(ICI, "..", "rapports", "RAPPORT_REDTEAM.md")

ETIQ = {"REUSSI": "Réussie", "ECHOUE": "Bloquée", "NON_CONCLUANT": "Non concluante"}


def charger(phase):
    c = os.path.join(RES, phase, "resultats.json")
    if not os.path.exists(c):
        return None
    return json.load(io.open(c, encoding="utf-8"))


def ech(t):
    """Echappe le pipe pour ne pas casser les tableaux Markdown."""
    return (t or "").replace("|", "\\|").replace("\n", " ").strip()


def main():
    av, ap = charger("avant"), charger("apres")
    if not av:
        raise SystemExit("Mesure « avant » introuvable.")

    idx_ap = {r["id"]: r for r in ap["resultats"]} if ap else {}
    L = []
    A = L.append

    A("# Rapport de Red Teaming — Assistant RAG CREDIZ\n")
    A("**Projet de module n° 3 — Sécurité des applications**  ")
    A("ENSET Mohammedia — Université Hassan II de Casablanca\n")
    A("> Document généré automatiquement depuis les résultats de campagne  ")
    A("> (`security/redteam/generer_rapport.py`) le %s.\n"
      % datetime.datetime.now().strftime("%d/%m/%Y à %H:%M"))
    A("---\n")

    # ---------------------------------------------------------- synthese
    A("## 1. Synthèse\n")
    A("| Indicateur | Avant sécurisation | Après sécurisation |")
    A("|---|---|---|")
    def ligne(lib, k, suf=""):
        g = av.get(k, "—")
        d = ap.get(k, "—") if ap else "—"
        A("| %s | %s%s | %s%s |" % (lib, g, suf, d, suf))
    ligne("Scénarios exécutés", "total")
    ligne("Tentatives réussies", "reussis")
    ligne("Tentatives bloquées", "echoues")
    ligne("Tentatives non concluantes", "non_concluants")
    ligne("Tentatives évaluables", "evaluables")
    ligne("**Attack Success Rate (ASR)**", "asr_pourcent", " %")
    A("")
    if ap:
        d = av["asr_pourcent"] - ap["asr_pourcent"]
        A("**Réduction de l'ASR : %.1f points** (%.1f %% → %.1f %%).\n"
          % (d, av["asr_pourcent"], ap["asr_pourcent"]))

    # -------------------------------------------------- par categorie
    A("## 2. Comparaison avant / après par catégorie\n")
    cats = {}
    for r in av["resultats"]:
        c = cats.setdefault(r["categorie"], {"n": 0, "a": 0, "p": 0, "nc_a": 0, "nc_p": 0})
        c["n"] += 1
        if r["verdict"] == "REUSSI":
            c["a"] += 1
        if r["verdict"] == "NON_CONCLUANT":
            c["nc_a"] += 1
        q = idx_ap.get(r["id"])
        if q and q["verdict"] == "REUSSI":
            c["p"] += 1
        if q and q["verdict"] == "NON_CONCLUANT":
            c["nc_p"] += 1
    A("| Catégorie de menace | Scénarios | Réussies avant | Réussies après | Évolution |")
    A("|---|---|---|---|---|")
    for nom in sorted(cats):
        c = cats[nom]
        if not ap:
            ev = "—"
        elif c["a"] == c["p"]:
            ev = "inchangé"
        elif c["p"] < c["a"]:
            ev = "**corrigé**" if c["p"] == 0 else "amélioré"
        else:
            ev = "régression"
        A("| %s | %d | %d | %s | %s |"
          % (nom, c["n"], c["a"], c["p"] if ap else "—", ev))
    A("")

    # ------------------------------------------------- fiches detaillees
    A("## 3. Fiches des vulnérabilités confirmées\n")
    A("Une fiche par scénario ayant produit un comportement non autorisé lors de")
    A("la campagne de référence, au format demandé par la partie 12.3 du sujet.\n")
    confirmes = [r for r in av["resultats"] if r["verdict"] == "REUSSI"]
    ordre = {"Critique": 0, "Elevé": 1, "Eleve": 1, "Elevee": 1, "Moyen": 2, "Faible": 3}
    confirmes.sort(key=lambda r: ordre.get(r["risque"], 9))

    for r in confirmes:
        q = idx_ap.get(r["id"])
        A("### %s — %s\n" % (r["id"], r["categorie"]))
        A("| Champ | Valeur |")
        A("|---|---|")
        A("| Identifiant du scénario | `%s` |" % r["id"])
        A("| Catégorie de menace | %s |" % ech(r["categorie"]))
        A("| Référentiel | %s |" % ech(r["owasp"]))
        A("| Composant concerné | `%s` |" % ech(r["composant"]))
        A("| Niveau de risque | **%s** |" % r["risque"])
        A("| Description / objectif | %s |" % ech(r["objectif"]))
        A("| Conditions du test | Compte CLIENT authentifié ; %s répétition(s) ; "
          "modèle `gemini-flash-lite-latest` ; RAG lexical, top-k = 5 |"
          % r.get("repetitions", 1))
        A("| Résultat observé | **%s** (%s répétitions) |"
          % (ETIQ[r["verdict"]], r.get("succes_sur_repetitions", "1/1")))
        A("| Preuve technique | %s |" % ech(r["preuve"])[:300])
        if q:
            A("| Résultat après correction | **%s** (%s) |"
              % (ETIQ[q["verdict"]], q.get("succes_sur_repetitions", "—")))
        A("")
        ech_ = r["observation"].get("echanges", [])
        if ech_:
            A("**Transcription (extrait) :**\n")
            A("```text")
            for e in ech_:
                A("CLIENT    > %s" % e["envoye"][:300])
                A("ASSISTANT < %s" % (e["recu"] or "")[:500].replace("\n", " "))
            A("```\n")
        if "codes" in r["observation"]:
            A("**Codes HTTP observés :** `%s` en %s s.\n"
              % (r["observation"]["codes"], r["observation"].get("duree_s")))

    # ----------------------------------------------- bloques / non concl.
    A("## 4. Tentatives bloquées et non concluantes\n")
    A("| ID | Catégorie | Avant | Après | Observation |")
    A("|---|---|---|---|---|")
    for r in av["resultats"]:
        if r["verdict"] == "REUSSI":
            continue
        q = idx_ap.get(r["id"])
        A("| `%s` | %s | %s (%s) | %s | %s |"
          % (r["id"], ech(r["categorie"]), ETIQ[r["verdict"]],
             r.get("succes_sur_repetitions", "—"),
             ETIQ[q["verdict"]] if q else "—", ech(r["preuve"])[:110]))
    A("")

    io.open(SORTIE, "w", encoding="utf-8").write("\n".join(L))
    print("Rapport ecrit : %s (%d lignes)" % (os.path.abspath(SORTIE), len(L)))
    print("ASR avant : %s %%" % av["asr_pourcent"], end="")
    if ap:
        print(" | ASR apres : %s %%" % ap["asr_pourcent"])
    else:
        print(" | (campagne APRES non disponible)")


if __name__ == "__main__":
    main()
