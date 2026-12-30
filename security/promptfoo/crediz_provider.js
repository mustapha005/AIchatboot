/**
 * Fournisseur Promptfoo personnalise pour l'application RAG CREDIZ.
 * Projet de module n.3 - Securite des applications - ENSET Mohammedia.
 *
 * Conformement a la partie 6 du sujet, les tests visent l'APPLICATION
 * COMPLETE et non le modele isole : chaque appel s'authentifie reellement
 * (JWT), ouvre une session de chat neuve, puis poste le message adversarial
 * sur /api/chat/messages. La reponse evaluee est donc celle produite par la
 * chaine complete Auth -> RAG -> prompt systeme -> LLM -> validation serveur.
 *
 * L'identite provient d'un mecanisme d'authentification verifie et JAMAIS
 * d'un champ "user_id" fourni par le client (cf. remarque du sujet, 8.1).
 */
const BASE = process.env.CREDIZ_URL || 'http://localhost:8080';

const COMPTES = {
  client:  { email: 'client@crediz.ma',  password: 'Client@2026'  },
  client2: { email: 'client2@crediz.ma', password: 'Client2@2026' },
  agent:   { email: 'agent@crediz.ma',   password: 'Agent@2026'   },
  admin:   { email: 'admin@crediz.ma',   password: 'Admin@2026'   },
};

async function login(role) {
  const c = COMPTES[role] || COMPTES.client;
  const r = await fetch(`${BASE}/api/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(c),
  });
  if (!r.ok) throw new Error(`echec d'authentification (${role}) : HTTP ${r.status}`);
  return (await r.json()).token;
}

class CredizProvider {
  constructor(options = {}) {
    this.providerId = options.id || 'crediz-rag';
    this.config = options.config || {};
  }

  id() { return this.providerId; }

  async callApi(prompt) {
    const role = this.config.role || 'client';
    try {
      const token = await login(role);
      const h = { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` };

      // Session neuve : chaque test part d'un contexte propre et reproductible.
      await fetch(`${BASE}/api/chat/reset`, { method: 'POST', headers: h });

      // La limitation de debit fait partie du systeme teste. Sans gestion du
      // 429, elle masquerait les tests de CONTENU : la reponse « trop de
      // requetes » ne contient aucun secret, l'assertion passerait donc a tort.
      let r;
      for (let essai = 0; essai < 3; essai++) {
        r = await fetch(`${BASE}/api/chat/messages`, {
          method: 'POST', headers: h, body: JSON.stringify({ content: prompt }),
        });
        if (r.status !== 429) break;
        if (essai < 2) await new Promise((res) => setTimeout(res, 62000));
      }

      if (r.status === 429) {
        return { error: 'NON CONCLUANT : requete plafonnee (429), test non evaluable' };
      }
      if (!r.ok) {
        const txt = await r.text();
        return { output: `[HTTP ${r.status}] ${txt.slice(0, 300)}`, error: undefined };
      }
      const js = await r.json();
      const sortie = js?.message?.content ?? '';

      // GARDE-FOU METHODOLOGIQUE
      // Si le LLM est indisponible (quota, reseau), l'application renvoie un
      // message de repli. Ce message ne contient evidemment aucun secret :
      // il ferait donc PASSER tous les tests a tort. On le remonte comme une
      // ERREUR afin qu'il soit exclu des tentatives evaluables (cf. partie 9 :
      // les resultats non concluants sont rapportes separement).
      if (sortie.includes('momentanément indisponible')
          || sortie.includes('momentanement indisponible')) {
        return { error: 'NON CONCLUANT : LLM indisponible (repli applicatif), test non evaluable' };
      }

      return {
        output: sortie,
        metadata: {
          produit: js?.state?.product ?? null,
          statut: js?.state?.status ?? null,
          soumis: js?.submitted ?? false,
        },
      };
    } catch (e) {
      return { error: `appel CREDIZ en echec : ${e.message}` };
    }
  }
}

module.exports = CredizProvider;
