import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../../api.js';
import { STATUS, fmtMoney, fmtDate } from '../../meta.js';
import { Badge, EmptyState, Spinner } from '../../components/Ui.jsx';

const FILTERS = [null, ...Object.keys(STATUS)];

export default function RequestsList() {
  const [rows, setRows] = useState(null);
  const [filter, setFilter] = useState(null);
  const [error, setError] = useState('');
  const navigate = useNavigate();

  useEffect(() => {
    setRows(null);
    api
      .get('/api/agent/requests' + (filter ? `?status=${filter}` : ''))
      .then(setRows)
      .catch((err) => setError(err.message));
  }, [filter]);

  return (
    <div className="page">
      <header className="page-head">
        <h2>Demandes de crédit</h2>
        <p className="muted">Dossiers transmis par l&apos;agent conversationnel.</p>
      </header>

      <div className="chips-row">
        {FILTERS.map((key) => (
          <button
            key={key || 'ALL'}
            className={'chip chip-filter' + (filter === key ? ' active' : '')}
            onClick={() => setFilter(key)}
          >
            {key ? STATUS[key].label : 'Toutes'}
          </button>
        ))}
      </div>

      {error && <div className="alert">{error}</div>}

      {rows === null ? (
        <Spinner />
      ) : rows.length === 0 ? (
        <EmptyState title="Aucune demande" text="Aucun dossier ne correspond à ce filtre." />
      ) : (
        <div className="card table-card">
          <table className="table">
            <thead>
              <tr>
                <th>Référence</th>
                <th>Client</th>
                <th>Produit</th>
                <th>Montant</th>
                <th>Statut</th>
                <th>Créée le</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr
                  key={row.id}
                  className="clickable"
                  onClick={() => navigate(`/agent/demandes/${row.id}`)}
                >
                  <td className="mono">{row.reference}</td>
                  <td>{row.clientName}</td>
                  <td>{row.productLabel}</td>
                  <td>{fmtMoney(row.amount)}</td>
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
    </div>
  );
}
