import { useEffect, useState } from 'react';
import { api } from '../../api.js';
import { useMeta, fmtMoney, fmtDate, maskRib } from '../../meta.js';
import { Badge, Modal, EmptyState, FieldGroups, Spinner } from '../../components/Ui.jsx';

export default function MyRequests() {
  const [rows, setRows] = useState(null);
  const [detail, setDetail] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const meta = useMeta();

  const load = async () => {
    try {
      setRows(await api.get('/api/client/requests'));
    } catch (err) {
      setError(err.message);
    }
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const open = async (id) => {
    try {
      setDetail(await api.get(`/api/client/requests/${id}`));
    } catch (err) {
      setError(err.message);
    }
  };

  const cancel = async () => {
    if (!detail) return;
    if (!window.confirm('Annuler définitivement cette demande ?')) return;
    setBusy(true);
    try {
      const updated = await api.post(`/api/client/requests/${detail.id}/cancel`);
      setDetail(updated);
      await load();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="page">
      <header className="page-head">
        <h2>Mes demandes</h2>
        <p className="muted">Suivez l&apos;avancement de vos dossiers de crédit.</p>
      </header>

      {error && <div className="alert">{error}</div>}

      {rows === null ? (
        <Spinner />
      ) : rows.length === 0 ? (
        <EmptyState
          title="Aucune demande pour le moment"
          text="Utilisez l'assistant crédit pour constituer votre premier dossier."
        />
      ) : (
        <div className="card table-card">
          <table className="table">
            <thead>
              <tr>
                <th>Référence</th>
                <th>Produit</th>
                <th>Montant</th>
                <th>Durée</th>
                <th>Statut</th>
                <th>Créée le</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr key={row.id} className="clickable" onClick={() => open(row.id)}>
                  <td className="mono">{row.reference}</td>
                  <td>{row.productLabel}</td>
                  <td>{fmtMoney(row.amount)}</td>
                  <td>{row.durationMonths > 0 ? `${row.durationMonths} mois` : '—'}</td>
                  <td>
                    <Badge status={row.status} />
                  </td>
                  <td>{fmtDate(row.createdAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {detail && (
        <Modal title={`Demande ${detail.reference}`} onClose={() => setDetail(null)} width="720px">
          <div className="detail-head">
            <Badge status={detail.status} />
            <span className="muted">
              {detail.productLabel} · {fmtMoney(detail.amount)}
              {detail.durationMonths > 0 ? ` · ${detail.durationMonths} mois` : ''}
            </span>
          </div>
          {detail.agentComment && (
            <div className="note-card">
              <strong>Message de votre conseiller :</strong> {detail.agentComment}
            </div>
          )}
          <FieldGroups fields={detail.fields} meta={meta} mask={maskRib} />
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
          </div>
          {detail.status === 'SUBMITTED' && (
            <div className="modal-actions">
              <button className="btn btn-danger" onClick={cancel} disabled={busy}>
                {busy ? <Spinner /> : 'Annuler cette demande'}
              </button>
            </div>
          )}
        </Modal>
      )}
    </div>
  );
}
