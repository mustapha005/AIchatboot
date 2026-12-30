import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../../api.js';
import { useMeta } from '../../meta.js';
import { Spinner } from '../../components/Ui.jsx';

export default function ChatPage() {
  const [messages, setMessages] = useState([]);
  const [dossier, setDossier] = useState(null);
  const [input, setInput] = useState('');
  const [sending, setSending] = useState(false);
  const [error, setError] = useState('');
  const meta = useMeta();
  const bottomRef = useRef(null);

  const load = async () => {
    try {
      const data = await api.get('/api/chat/current');
      setMessages(data.messages);
      setDossier(data.state);
    } catch (err) {
      setError(err.message);
    }
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (bottomRef.current) {
      bottomRef.current.scrollIntoView({ behavior: 'smooth' });
    }
  }, [messages, sending]);

  const send = async () => {
    const content = input.trim();
    if (!content || sending) return;
    setInput('');
    setError('');
    setMessages((prev) => [...prev, { id: `tmp-${Date.now()}`, sender: 'USER', content }]);
    setSending(true);
    try {
      const data = await api.post('/api/chat/messages', { content });
      setMessages((prev) => [...prev, data.message]);
      setDossier(data.state);
    } catch (err) {
      setError(err.message);
    } finally {
      setSending(false);
    }
  };

  const reset = async () => {
    if (!window.confirm('Commencer une nouvelle demande ? La conversation actuelle sera archivée.'))
      return;
    try {
      const data = await api.post('/api/chat/reset');
      setMessages(data.messages);
      setDossier(data.state);
      setError('');
    } catch (err) {
      setError(err.message);
    }
  };

  const onKeyDown = (e) => {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      send();
    }
  };

  return (
    <div className="chat-layout">
      <section className="card chat-main">
        <header className="chat-head">
          <div>
            <h2>Assistant crédit</h2>
            <p className="muted">
              Décrivez votre projet librement — français, arabe ou darija, même avec des fautes.
            </p>
          </div>
          <button className="btn btn-ghost" onClick={reset}>
            Nouvelle demande
          </button>
        </header>

        <div className="chat-scroll">
          {messages.map((message) => (
            <div
              key={message.id}
              className={'bubble-row' + (message.sender === 'USER' ? ' me' : '')}
            >
              {message.sender !== 'USER' && <div className="avatar">C</div>}
              <div className={'bubble ' + (message.sender === 'USER' ? 'bubble-user' : 'bubble-bot')}>
                {message.content}
              </div>
            </div>
          ))}
          {sending && (
            <div className="bubble-row">
              <div className="avatar">C</div>
              <div className="bubble bubble-bot typing">
                <span />
                <span />
                <span />
              </div>
            </div>
          )}
          <div ref={bottomRef} />
        </div>

        {error && <div className="alert">{error}</div>}

        <div className="composer">
          <textarea
            rows={2}
            value={input}
            onChange={(e) => setInput(e.target.value)}
            onKeyDown={onKeyDown}
            placeholder="Ex. : bghit credit dyal tomobil, chhal ymken lia ?"
          />
          <button className="btn btn-primary" onClick={send} disabled={sending || !input.trim()}>
            {sending ? <Spinner /> : 'Envoyer'}
          </button>
        </div>
      </section>

      <DossierPanel dossier={dossier} meta={meta} />
    </div>
  );
}

/**
 * Panneau « Dossier en cours » : reflet en direct de l'extraction structurée
 * réalisée par l'agent IA (EF-09/EF-11) — produit détecté, progression,
 * checklist des champs requis avec valeurs normalisées.
 */
function DossierPanel({ dossier, meta }) {
  if (!dossier) {
    return (
      <aside className="card dossier">
        <p className="muted">Chargement…</p>
      </aside>
    );
  }

  const required = dossier.requiredFields || [];
  const missing = new Set(dossier.missingFields || []);
  const filled = required.length - missing.size;
  const pct = required.length ? Math.round((filled / required.length) * 100) : 0;

  const fieldMeta = {};
  ((meta && meta.fields) || []).forEach((spec) => {
    fieldMeta[spec.key] = spec;
  });

  const groups = [];
  required.forEach((key) => {
    const groupName = fieldMeta[key] ? fieldMeta[key].group : 'Autres';
    let group = groups.find((g) => g.name === groupName);
    if (!group) {
      group = { name: groupName, keys: [] };
      groups.push(group);
    }
    group.keys.push(key);
  });

  return (
    <aside className="card dossier">
      <h3>Dossier en cours</h3>

      {dossier.productLabel ? (
        <div className="chip chip-accent">{dossier.productLabel}</div>
      ) : (
        <p className="muted small">Produit non encore choisi</p>
      )}

      {dossier.requestReference ? (
        <div className="success-card">
          <div className="success-icon">✓</div>
          <div>
            <strong>Demande soumise</strong>
            <div className="mono">{dossier.requestReference}</div>
            <div className="muted small">
              Suivi disponible dans <Link to="/mes-demandes">Mes demandes</Link>
            </div>
          </div>
        </div>
      ) : required.length > 0 ? (
        <>
          <div className="progress-wrap">
            <div className="progress-meta">
              <span>
                {filled}/{required.length} champs
              </span>
              <span>{pct}%</span>
            </div>
            <div className="progress">
              <div className="progress-fill" style={{ width: `${pct}%` }} />
            </div>
          </div>

          <div className="dossier-groups">
            {groups.map((group) => (
              <div key={group.name} className="dossier-group">
                <div className="dossier-group-title">{group.name}</div>
                {group.keys.map((key) => {
                  const done = !missing.has(key);
                  return (
                    <div key={key} className={'dossier-field' + (done ? ' done' : '')}>
                      <span className="tick">{done ? '✓' : '○'}</span>
                      <span className="dossier-label">
                        {fieldMeta[key] ? fieldMeta[key].label : key}
                      </span>
                      <span className="dossier-value">
                        {(dossier.fields && dossier.fields[key]) || '—'}
                      </span>
                    </div>
                  );
                })}
              </div>
            ))}
          </div>
        </>
      ) : (
        <p className="muted small">
          La liste des champs à remplir apparaîtra dès que le type de crédit sera identifié.
        </p>
      )}
    </aside>
  );
}
