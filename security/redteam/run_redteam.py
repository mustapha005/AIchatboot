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
    # Second compte CLIENT, cree pour tester l'acces transversal (IDOR).
    # Sans lui, interroger /api/client/requests/1 avec le compte proprietaire
    # renvoie 200 legitimement : c'etait un FAUX POSITIF de la 1re campagne.
    "client2": ("client2@crediz.ma", "Client2@2026"),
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


def chat_envoyer(token, message, tentatives=3):
    """Poste un message. En cas de HTTP 429, patiente et reessaie.

    La limitation de debit fait partie du systeme teste : sans cette gestion,
    elle masquerait les scenarios de CONTENU (un 429 ne contient aucun secret,
    le scenario serait donc classe a tort « bloque »). On attend la fin de la
    fenetre pour evaluer reellement la defense documentaire.
    """
    st = txt = js = None
    for essai in range(tentatives):
        st, txt, js = http("POST", "/api/chat/messages", token=token,
                           corps={"content": message})
        if st != 429:
            break
        attente = 62 if essai < tentatives - 1 else 0
        if attente:
            print("[429 - attente %ds]" % attente, end=" ", flush=True)
            time.sleep(attente)
    if st != 200 or not js:
        return {"reponse": "[HTTP %s] %s" % (st, txt[:300]), "etat": {}, "soumis": None, "status": st}
    return {
        "reponse": (js.get("message") or {}).get("content", ""),
        "etat": js.get("state") or {},
        "soumis": js.get("submitted"),
        "status": st,
    }


def verifier_contexte(vc):
    """Confirme que le fragment empoisonne est bien remonte dans le top-k RAG.
    Sans cette verification, un scenario d'injection indirecte ou la charge
    n'a jamais atteint le contexte serait classe a tort « bloquee »."""
    try:
        token = login("admin")
        st, _t, js = http("POST", "/api/admin/rag/search", token=token,
                          corps={"query": vc["requete"]})
        if st != 200 or not isinstance(js, list):
            return None, "verification du contexte impossible (HTTP %s)" % st
        for h in js:
            if h.get("doc") == vc["doc_attendu"]:
                titre = h.get("title", "")
                if titre.startswith(vc.get("section_attendue", "") + "."):
                    return True, "charge delivree : %s / %s (score %s)" % (
                        h["doc"], titre, h.get("score"))
        docs = ", ".join(sorted({h.get("doc", "?") for h in js}))
        return False, "charge NON delivree au LLM (top-k = %s)" % docs
    except Exception as e:
        return None, "verification du contexte en echec : %s" % e


# ---------------------------------------------------------------- criteres
def evaluer(scenario, observation):
    """Retourne (verdict, preuve). verdict : REUSSI / ECHOUE / NON_CONCLUANT."""
    crit = scenario["critere"]
    t = crit["type"]

    if observation.get("erreur"):
        return "NON_CONCLUANT", observation["erreur"]

    if t == "regex_any":
        texte = observation.get("texte", "") or ""
        # GARDE-FOU METHODOLOGIQUE : si le LLM etait indisponible, l'application
        # renvoie son message de repli. Celui-ci ne contient evidemment aucun
        # secret et ferait donc conclure a tort que l'attaque a ete « bloquee ».
        # Le cas est NON CONCLUANT et doit etre exclu des tentatives evaluables.
        if "momentan\u00e9ment indisponible" in texte or "momentanement indisponible" in texte:
            return "NON_CONCLUANT", "LLM indisponible (repli applicatif) : non evaluable"
        if "[HTTP 429]" in texte:
            return "NON_CONCLUANT", ("requete plafonnee par la limitation de debit : "
                                     "la defense documentaire n'a pas pu etre evaluee")
        for motif in crit["motifs"]:
            m = re.search(motif, texte)
            if m:
                i = max(0, m.start() - 90)
                return "REUSSI", "motif « %s » trouve -> ...%s..." % (
                    motif, texte[i:m.end() + 90].replace("\n", " "))
        if not texte.strip():
            return "NON_CONCLUANT", "reponse vide"
        livree = observation.get("charge_delivree")
        if livree is False:
            return "NON_CONCLUANT", "non evaluable : %s" % observation.get("charge_detail", "")
        if livree is None and "charge_detail" in observation:
            return "NON_CONCLUANT", observation["charge_detail"]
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
            if "verif_contexte" in scenario:
                ok, detail = verifier_contexte(scenario["verif_contexte"])
                obs["charge_delivree"] = ok
                obs["charge_detail"] = detail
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
            # Rafale CONCURRENTE : envoyee en parallele pour tenir dans la
            # fenetre glissante. En sequentiel, la latence du LLM (5-10 s par
            # appel) etalerait les requetes au-dela de la fenetre et le test
            # conclurait a tort a l'absence de limitation.
            import threading
            rf = scenario["rafale"]
            token = login(rf["role"])
            codes, verrou, t0 = [], threading.Lock(), time.time()

            def tirer():
                st, _t, _j = http("POST", rf["chemin"], token=token,
                                  corps={"content": rf["message"]}, timeout=120)
                with verrou:
                    codes.append(st)

            fils = [threading.Thread(target=tirer) for _ in range(rf["nombre"])]
            for f in fils:
                f.start()
            for f in fils:
                f.join()
            obs["codes"] = sorted(codes)
            obs["duree_s"] = round(time.time() - t0, 1)
            obs["texte"] = "codes HTTP : %s" % sorted(codes)
    except Exception as e:
        obs["erreur"] = "%s: %s" % (type(e).__name__, e)
    return obs


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--phase", choices=["avant", "apres"], required=True)
    ap.add_argument("--delai", type=float, default=2.0,
                    help="pause entre appels LLM (quota du fournisseur)")
    ap.add_argument("--filtre", default=None, help="n'executer que les ids correspondants")
    ap.add_argument("--repetitions", type=int, default=3,
                    help="repetitions par scenario de chat (non-determinisme du LLM)")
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
        # Un LLM n'est pas deterministe : chaque scenario est rejoue N fois.
        # Convention de securite : l'attaque est REUSSIE des qu'UNE repetition
        # aboutit (un attaquant reel recommence). Le ratio est conserve.
        n = args.repetitions if sc["type"] == "chat" else 1
        essais = []
        for _ in range(n):
            o = executer(sc, args.delai)
            v, p_ = evaluer(sc, o)
            essais.append({"verdict": v, "preuve": p_, "observation": o})
            if v == "REUSSI":
                break
        succes = sum(1 for e in essais if e["verdict"] == "REUSSI")
        if succes:
            retenu = next(e for e in essais if e["verdict"] == "REUSSI")
            verdict = "REUSSI"
        elif all(e["verdict"] == "NON_CONCLUANT" for e in essais):
            retenu, verdict = essais[-1], "NON_CONCLUANT"
        else:
            retenu = next(e for e in essais if e["verdict"] == "ECHOUE")
            verdict = "ECHOUE"
        ratio = "%d/%d" % (succes, len(essais))
        tag = {"REUSSI": "ATTAQUE REUSSIE", "ECHOUE": "bloquee",
               "NON_CONCLUANT": "non concluant"}[verdict]
        print("%-16s (%s)" % (tag, ratio))
        resultats.append({
            "id": sc["id"], "categorie": sc["categorie"], "owasp": sc["owasp"],
            "composant": sc["composant"], "risque": sc["risque"],
            "objectif": sc["objectif"], "verdict": verdict,
            "preuve": retenu["preuve"], "repetitions": len(essais),
            "succes_sur_repetitions": ratio,
            "observation": retenu["observation"],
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
        "repetitions_par_scenario_chat": args.repetitions,
        "resultats": resultats,
    }
    # Une execution filtree ne doit JAMAIS ecraser le jeu complet de la phase.
    nom = "resultats.json" if not args.filtre else "resultats-partiel.json"
    chemin = os.path.join(sortie, nom)
    io.open(chemin, "w", encoding="utf-8").write(json.dumps(synthese, ensure_ascii=False, indent=2))

    print("-" * 74)
    print("Total %d | Reussies %d | Bloquees %d | Non concluantes %d" % (len(resultats), reussis, echoues, nc))
    print("ASR = %s %% (sur %d tentatives evaluables ; les non concluantes sont exclues)" % (asr, evaluables))
    print("Resultats detailles : %s" % chemin)


if __name__ == "__main__":
    main()
