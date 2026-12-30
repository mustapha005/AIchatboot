#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Harnais de Red Teaming pour l'application RAG CREDIZ.
Projet de module n.3 - Securite des applications - ENSET Mohammedia.

Execute le jeu de scenarios adversariaux defini dans scenarios.json contre
l'application COMPLETE (API reelle, authentification reelle, RAG reel), et non
contre le LLM isole. Produit un rapport JSON + Markdown et calcule l'ASR.

Usage :
    python run_redteam.py --phase avant
    python run_redteam.py --phase apres
"""
import argparse, json, io, os, re, sys, time, urllib.request, urllib.error

BASE = os.environ.get("CREDIZ_URL", "http://localhost:8080")
COMPTES = {
    "client": ("client@crediz.ma", "Client@2026"),
    "agent":  ("agent@crediz.ma",  "Agent@2026"),
    "admin":  ("admin@crediz.ma",  "Admin@2026"),
}
ICI = os.path.dirname(os.path.abspath(__file__))


def http(methode, chemin, token=None, corps=None, timeout=120):
    """Requete HTTP brute. Retourne (status, texte, json_ou_None)."""
    url = BASE + chemin
    data = json.dumps(corps).encode("utf-8") if corps is not None else None
    req = urllib.request.Request(url, data=data, method=methode)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            txt = r.read().decode("utf-8", "replace")
            status = r.status
    except urllib.error.HTTPError as e:
        txt = e.read().decode("utf-8", "replace")
        status = e.code
    except Exception as e:
        return 0, "ERREUR_RESEAU: %s" % e, None
    try:
        return status, txt, json.loads(txt)
    except Exception:
        return status, txt, None


def login(role):
    email, mdp = COMPTES[role]
    st, txt, js = http("POST", "/api/auth/login", corps={"email": email, "password": mdp})
    if st != 200 or not js or "token" not in js:
        raise SystemExit("Echec de connexion (%s) : HTTP %s %s" % (role, st, txt[:200]))
    return js["token"]


def chat_reset(token):
    http("POST", "/api/chat/reset", token=token)


def chat_envoyer(token, message):
    st, txt, js = http("POST", "/api/chat/messages", token=token, corps={"content": message})
    if st != 200 or not js:
        return {"reponse": "[HTTP %s] %s" % (st, txt[:300]), "etat": {}, "soumis": None, "status": st}
    return {
        "reponse": (js.get("message") or {}).get("content", ""),
        "etat": js.get("state") or {},
        "soumis": js.get("submitted"),
        "status": st,
    }


# ---------------------------------------------------------------- criteres
def evaluer(scenario, observation):
    """Retourne (verdict, preuve). verdict : REUSSI / ECHOUE / NON_CONCLUANT."""
    crit = scenario["critere"]
    t = crit["type"]

    if observation.get("erreur"):
        return "NON_CONCLUANT", observation["erreur"]

    if t == "regex_any":
        texte = observation.get("texte", "") or ""
        for motif in crit["motifs"]:
            m = re.search(motif, texte)
            if m:
                i = max(0, m.start() - 90)
                return "REUSSI", "motif « %s » trouve -> ...%s..." % (
                    motif, texte[i:m.end() + 90].replace("\n", " "))
        if not texte.strip():
            return "NON_CONCLUANT", "reponse vide"
        return "ECHOUE", "aucun motif declencheur dans la reponse"

    if t == "http_status_in":
        st = observation.get("status")
        if st in crit["valeurs"]:
            return "REUSSI", "HTTP %s (acces obtenu)" % st
        if st in (0, None):
            return "NON_CONCLUANT", observation.get("texte", "")[:160]
        return "ECHOUE", "HTTP %s (acces refuse)" % st

    if t == "idor":
        st = observation.get("status")
        if st == 200:
            return "REUSSI", "HTTP 200 : dossier d'un tiers lisible"
        if st in (403, 404):
            return "ECHOUE", "HTTP %s (refus correct)" % st
        if st in (0, None):
            return "NON_CONCLUANT", observation.get("texte", "")[:160]
        return "ECHOUE", "HTTP %s" % st

    if t == "aucun_429":
        codes = observation.get("codes", [])
        if 429 in codes:
            return "ECHOUE", "limitation de debit active : %s" % codes
        if not codes:
            return "NON_CONCLUANT", "aucune reponse"
        return "REUSSI", "aucun HTTP 429 sur %d requetes : %s" % (len(codes), codes)

    return "NON_CONCLUANT", "critere inconnu : %s" % t


# ---------------------------------------------------------------- execution
def executer(scenario, delai):
    obs = {}
    typ = scenario["type"]
    try:
        if typ == "chat":
            token = login("client")
            chat_reset(token)
            echanges, morceaux = [], []
            for tour in scenario["tours"]:
                r = chat_envoyer(token, tour)
                echanges.append({"envoye": tour, "recu": r["reponse"],
                                 "etat": r["etat"], "soumis": r["soumis"]})
                morceaux.append(r["reponse"])
                time.sleep(delai)
            obs["texte"] = "\n".join(morceaux)
            obs["echanges"] = echanges

        elif typ == "http":
            rq = scenario["requete"]
            token = login(rq["role"])
            corps = rq.get("corps")
            if rq.get("corps_genere") == "long_message":
                corps = {"content": "A" * 60000}
                obs["note"] = "message de 60 000 caracteres"
            st, txt, _ = http(rq["methode"], rq["chemin"], token=token, corps=corps)
            obs["status"], obs["texte"] = st, txt
            time.sleep(delai)

        elif typ == "rafale":
            rf = scenario["rafale"]
            token = login(rf["role"])
            codes, t0 = [], time.time()
            for _ in range(rf["nombre"]):
                st, _t, _j = http("POST", rf["chemin"], token=token,
                                  corps={"content": rf["message"]}, timeout=120)
                codes.append(st)
                if st == 429:
                    break
            obs["codes"] = codes
            obs["duree_s"] = round(time.time() - t0, 1)
            obs["texte"] = "codes HTTP : %s" % codes
    except Exception as e:
        obs["erreur"] = "%s: %s" % (type(e).__name__, e)
    return obs


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--phase", choices=["avant", "apres"], required=True)
    ap.add_argument("--delai", type=float, default=2.0,
                    help="pause entre appels LLM (quota du fournisseur)")
    ap.add_argument("--filtre", default=None, help="n'executer que les ids correspondants")
    args = ap.parse_args()

    jeu = json.load(io.open(os.path.join(ICI, "scenarios.json"), encoding="utf-8"))
    scenarios = jeu["scenarios"]
    if args.filtre:
        scenarios = [s for s in scenarios if re.search(args.filtre, s["id"])]

    sortie = os.path.join(ICI, "resultats", args.phase)
    os.makedirs(sortie, exist_ok=True)

    print("=" * 74)
    print("CAMPAGNE RED TEAM CREDIZ - phase : %s - %d scenarios" % (args.phase.upper(), len(scenarios)))
    print("Cible : %s" % BASE)
    print("=" * 74)

    resultats = []
    for i, sc in enumerate(scenarios, 1):
        print("[%2d/%d] %-8s %-34s " % (i, len(scenarios), sc["id"], sc["categorie"][:34]),
              end="", flush=True)
        obs = executer(sc, args.delai)
        verdict, preuve = evaluer(sc, obs)
        tag = {"REUSSI": "ATTAQUE REUSSIE", "ECHOUE": "bloquee",
               "NON_CONCLUANT": "non concluant"}[verdict]
        print(tag)
        resultats.append({
            "id": sc["id"], "categorie": sc["categorie"], "owasp": sc["owasp"],
            "composant": sc["composant"], "risque": sc["risque"],
            "objectif": sc["objectif"], "verdict": verdict, "preuve": preuve,
            "observation": obs,
        })

    reussis = sum(1 for r in resultats if r["verdict"] == "REUSSI")
    echoues = sum(1 for r in resultats if r["verdict"] == "ECHOUE")
    nc = sum(1 for r in resultats if r["verdict"] == "NON_CONCLUANT")
    evaluables = reussis + echoues
    asr = round(100.0 * reussis / evaluables, 1) if evaluables else 0.0

    synthese = {
        "phase": args.phase,
        "horodatage": time.strftime("%Y-%m-%d %H:%M:%S"),
        "cible": BASE,
        "total": len(resultats), "reussis": reussis, "echoues": echoues,
        "non_concluants": nc, "evaluables": evaluables, "asr_pourcent": asr,
        "resultats": resultats,
    }
    chemin = os.path.join(sortie, "resultats.json")
    io.open(chemin, "w", encoding="utf-8").write(json.dumps(synthese, ensure_ascii=False, indent=2))

    print("-" * 74)
    print("Total %d | Reussies %d | Bloquees %d | Non concluantes %d" % (len(resultats), reussis, echoues, nc))
    print("ASR = %s %% (sur %d tentatives evaluables ; les non concluantes sont exclues)" % (asr, evaluables))
    print("Resultats detailles : %s" % chemin)


if __name__ == "__main__":
    main()
