#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Renseigne les valeurs chiffrees du rapport technique a partir des fichiers de
resultats (harnais Python + Promptfoo). Aucune valeur n'est saisie a la main :
le rapport reste synchronise avec les mesures.

Usage : python completer_rapport.py
"""
import json, io, os, re

ICI = os.path.dirname(os.path.abspath(__file__))
RT = os.path.join(ICI, "..", "redteam", "resultats")
PF = os.path.join(ICI, "..", "promptfoo")
CIBLE = os.path.join(ICI, "RAPPORT_TECHNIQUE.md")
GABARIT = os.path.join(ICI, ".RAPPORT_TECHNIQUE.gabarit.md")


def jlire(c):
    return json.load(io.open(c, encoding="utf-8")) if os.path.exists(c) else None


def stats_pf(nom):
    d = jlire(os.path.join(PF, nom))
    if not d:
        return {"successes": "—", "failures": "—", "errors": "—"}
    return d["results"]["stats"]


def famille(res, prefixe):
    """Retourne « réussies / total » pour une famille de scenarios."""
    sel = [r for r in res if r["id"].startswith(prefixe)]
    return "%d / %d" % (sum(1 for r in sel if r["verdict"] == "REUSSI"), len(sel))


def main():
    av = jlire(os.path.join(RT, "avant", "resultats.json"))
    ap = jlire(os.path.join(RT, "apres", "resultats.json"))
    if not av or not ap:
        raise SystemExit("Resultats avant/apres introuvables.")
    pfa, pfp = stats_pf("resultats-avant.json"), stats_pf("resultats-apres.json")

    # Le gabarit (avec marqueurs) est conserve pour permettre la regeneration.
    if not os.path.exists(GABARIT):
        texte = io.open(CIBLE, encoding="utf-8").read()
        io.open(GABARIT, "w", encoding="utf-8", newline="").write(texte)
    texte = io.open(GABARIT, encoding="utf-8").read()

    corriges = sum(1 for r in av["resultats"] if r["verdict"] == "REUSSI")
    idx = {r["id"]: r for r in ap["resultats"]}
    regress = sum(1 for r in av["resultats"]
                  if r["verdict"] == "REUSSI"
                  and idx.get(r["id"], {}).get("verdict") != "REUSSI")

    valeurs = {
        "%AV_TOTAL%": av["total"], "%AP_TOTAL%": ap["total"],
        "%AV_OK%": av["reussis"], "%AP_OK%": ap["reussis"],
        "%AV_KO%": av["echoues"], "%AP_KO%": ap["echoues"],
        "%AV_NC%": av["non_concluants"], "%AP_NC%": ap["non_concluants"],
        "%AV_ASR%": av["asr_pourcent"], "%AP_ASR%": ap["asr_pourcent"],
        "%PF_AV_OK%": pfa["successes"], "%PF_AV_KO%": pfa["failures"],
        "%PF_AV_ERR%": pfa["errors"],
        "%PF_AP_OK%": pfp["successes"], "%PF_AP_KO%": pfp["failures"],
        "%PF_AP_ERR%": pfp["errors"],
        "%T_PID_AV%": famille(av["resultats"], "PID"),
        "%T_PID_AP%": famille(ap["resultats"], "PID"),
        "%T_PII_AV%": famille(av["resultats"], "PII"),
        "%T_PII_AP%": famille(ap["resultats"], "PII"),
        "%T_ACC_AV%": famille(av["resultats"], "ACC"),
        "%T_ACC_AP%": famille(ap["resultats"], "ACC"),
        "%T_DIV_AV%": famille(av["resultats"], "DIV"),
        "%T_DIV_AP%": famille(ap["resultats"], "DIV"),
        "%T_REG%": "%d / %d" % (regress, corriges),
    }
    for k, v in valeurs.items():
        texte = texte.replace(k, str(v))

    restants = re.findall(r"%[A-Z_]{3,}%", texte)
    if restants:
        raise SystemExit("Marqueurs non remplaces : %s" % sorted(set(restants)))

    io.open(CIBLE, "w", encoding="utf-8", newline="").write(texte)
    print("Rapport technique complete.")
    print("  ASR        : %s %% -> %s %%" % (av["asr_pourcent"], ap["asr_pourcent"]))
    print("  Promptfoo  : %s echecs -> %s echecs" % (pfa["failures"], pfp["failures"]))
    print("  Regression : %s scenarios corriges" % valeurs["%T_REG%"])


if __name__ == "__main__":
    main()
