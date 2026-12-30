import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../../api.js';
import { STATUS, useMeta, fmtMoney, fmtDate, maskRib } from '../../meta.js';
import { Badge, FieldGroups, Spinner } from '../../components/Ui.jsx';

const DECISION_OPTIONS = ['IN_REVIEW', 'DOCS_PENDING', 'APPROVED', 'REJECTED', 'CANCELLED'];

export default function RequestDetail() {
  const { id } = useParams();
  const meta = useMeta();
  const [detail, setDetail] = useState(null);
  const [status, setStatus] = useState('IN_REVIEW');
  const [comment, setComment] = useState('');
  const [error, setError] = useState('');
  const [saved, setSaved] = useState(false);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    api
      .get(`/api/agent/requests/${id}`)
      .then((data) => {
        setDetail(data);
        setStatus(data.status === 'SUBMITTED' ? 'IN_REVIEW' : data.status);
        setComment(data.agentComment || '');
      })
      .catch((err) => setError(err.message));
  }, [id]);

  const decide = async () => {
    setBusy(true);
    setError('');
    setSaved(false);
    try {
      const updated = await api.patch(`/api/agent/requests/${id}/decision`, { status, comment });
      setDetail(updated);
      setSaved(true);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  if (!detail) {
    return (
      <div className="page">
        {error ? <div className="alert">{error}</div> : <Spinner />}
      </div>
    );
  }

  const options = detail.status === 'APPROVED' ? [...DECISION_OPTIONS, 'EXECUTED'] : DECISION_OPTIONS;

  return (
    <div className="page">
      <header className="page-head">
        <div>
          <Link to="/agent/demandes" className="muted small">
            ← Retour aux demandes
          </Link>
          <h2>
            <span className="mono">{detail.reference}</span> <Badge status={detail.status} />
          </h2>
          <p className="muted">
            {detail.clientName} · compte {detail.clientAccountEmail}
          </p>
        </div>
      </header>

      <div className="detail-grid">
        <div className="detail-main">
          <div className="cards-row">
            <div className="card stat-card">
              <div className="stat-label">Montant demandé</div>
              <div className="stat-value">{fmtMoney(detail.amount)}</div>
            </div>
            <div className="card stat-card">
              <div className="stat-label">Durée</div>
              <div className="stat-value">
                {detail.durationMonths > 0 ? `${detail.durationMonths} mois` : '—'}
              </div>
            </div>
            <div className="card stat-card">
              <div className="stat-label">Revenu mensuel</div>
              <div className="stat-value">{fmtMoney(detail.monthlyIncome)}</div>
            </div>
            <div className="card stat-card">
              <div className="stat-label">Charges</div>
              <div className="stat-value">{fmtMoney(detail.charges)}</div>
            </div>
          </div>

          <div className="card">
            <h3>Dossier complet — {detail.productLabel}</h3>
            <FieldGroups fields={detail.fields} meta={meta} mask={maskRib} />
          </div>
        </div>

        <aside className="detail-side">
          <div className="card">
            <h3>Décision (EF-19 / EF-21)</h3>
            <label className="field">
              <span>Nouveau statut</span>
              <select value={status} onChange={(e) => setStatus(e.target.value)}>
                {options.map((key) => (
                  <option key={key} value={key}>
                    {STATUS[key].label}
                  </option>
                ))}
              </select>
            </label>
            {detail.status !== 'APPROVED' && (
              <p className="muted small">
                La confirmation finale « Exécutée » n&apos;est disponible qu&apos;après validation
                du dossier.
              </p>
            )}
            <label className="field">
              <span>Commentaire pour le client</span>
              <textarea
                rows={4}
                value={comment}
                onChange={(e) => setComment(e.target.value)}
                placeholder="Ex. : merci de fournir vos 3 derniers bulletins de paie."
              />
            </label>
            {error && <div className="alert">{error}</div>}
            {saved && <div className="alert alert-success">Statut mis à jour, client notifié par e-mail.</div>}
            <button className="btn btn-primary btn-block" onClick={decide} disabled={busy}>
              {busy ? <Spinner /> : 'Enregistrer et notifier le client'}
            </button>
          </div>

          <div className="card">
            <h3>Historique</h3>
            <div className="timeline">
              <div>
                <span className="muted">Créée :</span> {fmtDate(detail.createdAt)}
              </div>
              {detail.decisionAt && (
                <div>
                  <span className="muted">Décision :</span> {fmtDate(detail.decisionAt)}
                </div>
              )}
              {detail.executedAt && (
                <div>
                  <span className="muted">Exécution :</span> {fmtDate(detail.executedAt)}
                </div>
              )}
              {detail.emailSentAt && (
                <div>
                  <span className="muted">Dernier e-mail :</span> {fmtDate(detail.emailSentAt)}
                </div>
              )}
              {detail.agentName && (
                <div>
                  <span className="muted">Agent :</span> {detail.agentName}
                </div>
              )}
            </div>
          </div>
        </aside>
      </div>
    </div>
  );
}
