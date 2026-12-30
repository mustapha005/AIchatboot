import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ResponsiveContainer,
  LineChart,
  Line,
  BarChart,
  Bar,
  PieChart,
  Pie,
  Cell,
  XAxis,
  YAxis,
  Tooltip,
  CartesianGrid,
  Legend,
} from 'recharts';
import { api } from '../../api.js';
import { STATUS, fmtMoney, fmtDate } from '../../meta.js';
import { Badge, StatCard, Spinner } from '../../components/Ui.jsx';

const PALETTE = ['#E8590C', '#1971C2', '#2F9E44', '#E8890C', '#845EF7', '#E03131', '#0CA678'];
const PENDING_STATUSES = ['SUBMITTED', 'IN_REVIEW', 'DOCS_PENDING'];

export default function Dashboard() {
  const [data, setData] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    api
      .get('/api/agent/analytics/overview')
      .then(setData)
      .catch((err) => setError(err.message));
  }, []);

  if (error) {
    return (
      <div className="page">
        <div className="alert">{error}</div>
      </div>
    );
  }
  if (!data) {
    return (
      <div className="page">
        <Spinner />
      </div>
    );
  }

  const { requests, chat } = data;

  const pending = PENDING_STATUSES.reduce((sum, key) => sum + (requests.byStatus[key] || 0), 0);

  const byProduct = requests.byProduct.map((item) => ({
    ...item,
    shortLabel: item.label.replace('Crédit ', '').replace('Regroupement des Crédits', 'Regroupement'),
  }));

  const byStatus = Object.entries(requests.byStatus)
    .filter(([, value]) => value > 0)
    .map(([key, value]) => ({
      name: STATUS[key] ? STATUS[key].label : key,
      value,
    }));

  return (
    <div className="page">
      <header className="page-head">
        <h2>Tableau de bord</h2>
        <p className="muted">Vue d&apos;ensemble de l&apos;activité des demandes CREDIZ.</p>
      </header>

      <div className="cards-row">
        <StatCard label="En attente de traitement" value={pending} hint="soumises, en cours ou docs. en attente" />
        <StatCard label="Demandes totales" value={requests.total} />
        <StatCard label="Taux d'acceptation" value={`${requests.approvalRate}%`} hint="sur dossiers décidés" />
      </div>

      <div className="charts-grid">
        <div className="card chart-card">
          <h3>Demandes par mois</h3>
          <ResponsiveContainer width="100%" height={240}>
            <LineChart data={requests.byMonth}>
              <CartesianGrid strokeDasharray="3 3" stroke="#eee5d8" />
              <XAxis dataKey="month" fontSize={12} />
              <YAxis allowDecimals={false} fontSize={12} />
              <Tooltip />
              <Line type="monotone" dataKey="count" name="Demandes" stroke="#E8590C" strokeWidth={2.5} />
            </LineChart>
          </ResponsiveContainer>
        </div>

        <div className="card chart-card">
          <h3>Demandes par produit</h3>
          <ResponsiveContainer width="100%" height={240}>
            <BarChart data={byProduct}>
              <CartesianGrid strokeDasharray="3 3" stroke="#eee5d8" />
              <XAxis dataKey="shortLabel" fontSize={11} interval={0} angle={-15} textAnchor="end" height={50} />
              <YAxis allowDecimals={false} fontSize={12} />
              <Tooltip />
              <Bar dataKey="count" name="Demandes" fill="#1971C2" radius={[6, 6, 0, 0]} />
            </BarChart>
          </ResponsiveContainer>
        </div>

        <div className="card chart-card">
          <h3>Répartition par statut</h3>
          {byStatus.length === 0 ? (
            <p className="muted">Aucune demande enregistrée.</p>
          ) : (
            <ResponsiveContainer width="100%" height={240}>
              <PieChart>
                <Pie data={byStatus} dataKey="value" nameKey="name" innerRadius={55} outerRadius={85} paddingAngle={3}>
                  {byStatus.map((entry, index) => (
                    <Cell key={entry.name} fill={PALETTE[index % PALETTE.length]} />
                  ))}
                </Pie>
                <Tooltip />
                <Legend />
              </PieChart>
            </ResponsiveContainer>
          )}
        </div>

        <div className="card chart-card">
          <h3>Messages du chat (14 jours)</h3>
          <ResponsiveContainer width="100%" height={240}>
            <LineChart data={chat.perDay}>
              <CartesianGrid strokeDasharray="3 3" stroke="#eee5d8" />
              <XAxis dataKey="day" fontSize={11} />
              <YAxis allowDecimals={false} fontSize={12} />
              <Tooltip />
              <Line type="monotone" dataKey="count" name="Messages" stroke="#0CA678" strokeWidth={2.5} />
            </LineChart>
          </ResponsiveContainer>
        </div>
      </div>

      <div className="card table-card">
        <h3 className="table-title">Dernières demandes</h3>
        {requests.recent.length === 0 ? (
          <p className="muted" style={{ padding: '0 20px 20px' }}>
            Aucune demande pour le moment.
          </p>
        ) : (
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
              {requests.recent.map((row) => (
                <tr key={row.id}>
                  <td className="mono">
                    <Link to={`/agent/demandes/${row.id}`}>{row.reference}</Link>
                  </td>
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
        )}
      </div>
    </div>
  );
}
