import { useEffect, useState } from 'react';
import { api } from '../../api.js';
import { fmtDay } from '../../meta.js';
import { Modal, RoleChip, Spinner, EmptyState } from '../../components/Ui.jsx';

const EMPTY_FORM = { fullName: '', email: '', role: 'CLIENT', password: '' };

export default function Users() {
  const [rows, setRows] = useState(null);
  const [query, setQuery] = useState('');
  const [roleFilter, setRoleFilter] = useState('');
  const [modal, setModal] = useState(null); // { mode: 'create' } | { mode: 'edit', user }
  const [form, setForm] = useState(EMPTY_FORM);
  const [error, setError] = useState('');
  const [modalError, setModalError] = useState('');
  const [busy, setBusy] = useState(false);

  const load = async () => {
    try {
      setRows(await api.get('/api/admin/users'));
    } catch (err) {
      setError(err.message);
    }
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const filtered = (rows || []).filter((user) => {
    const q = query.trim().toLowerCase();
    const matchesQuery =
      !q || user.fullName.toLowerCase().includes(q) || user.email.toLowerCase().includes(q);
    const matchesRole = !roleFilter || user.role === roleFilter;
    return matchesQuery && matchesRole;
  });

  const openCreate = () => {
    setForm(EMPTY_FORM);
    setModalError('');
    setModal({ mode: 'create' });
  };

  const openEdit = (user) => {
    setForm({ fullName: user.fullName, email: user.email, role: user.role, password: '' });
    setModalError('');
    setModal({ mode: 'edit', user });
  };

  const save = async (e) => {
    e.preventDefault();
    setBusy(true);
    setModalError('');
    try {
      if (modal.mode === 'create') {
        await api.post('/api/admin/users', form);
      } else {
        await api.put(`/api/admin/users/${modal.user.id}`, form);
      }
      setModal(null);
      await load();
    } catch (err) {
      setModalError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const toggle = async (user) => {
    setError('');
    try {
      await api.patch(`/api/admin/users/${user.id}/status`, { enabled: !user.enabled });
      await load();
    } catch (err) {
      setError(err.message);
    }
  };

  const remove = async (user) => {
    if (!window.confirm(`Supprimer définitivement le compte de ${user.fullName} ?`)) return;
    setError('');
    try {
      await api.del(`/api/admin/users/${user.id}`);
      await load();
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <div className="page">
      <header className="page-head">
        <div>
          <h2>Utilisateurs</h2>
          <p className="muted">
            Création de comptes réservée à l&apos;administrateur — aucune auto-inscription.
          </p>
        </div>
        <button className="btn btn-primary" onClick={openCreate}>
          + Nouvel utilisateur
        </button>
      </header>

      <div className="toolbar">
        <input
          className="input"
          placeholder="Rechercher un nom ou un e-mail…"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
        />
        <select className="input" value={roleFilter} onChange={(e) => setRoleFilter(e.target.value)}>
          <option value="">Tous les rôles</option>
          <option value="CLIENT">Clients</option>
          <option value="AGENT">Agents SOFAC</option>
          <option value="ADMIN">Administrateurs</option>
        </select>
      </div>

      {error && <div className="alert">{error}</div>}

      {rows === null ? (
        <Spinner />
      ) : filtered.length === 0 ? (
        <EmptyState title="Aucun utilisateur" text="Ajustez la recherche ou créez un compte." />
      ) : (
        <div className="card table-card">
          <table className="table">
            <thead>
              <tr>
                <th>Nom</th>
                <th>E-mail</th>
                <th>Rôle</th>
                <th>Statut</th>
                <th>Créé le</th>
                <th className="right">Actions</th>
              </tr>
            </thead>
            <tbody>
              {filtered.map((user) => (
                <tr key={user.id}>
                  <td>{user.fullName}</td>
                  <td className="mono">{user.email}</td>
                  <td>
                    <RoleChip role={user.role} />
                  </td>
                  <td>
                    <button
                      className={'switch' + (user.enabled ? ' on' : '')}
                      onClick={() => toggle(user)}
                      title={user.enabled ? 'Désactiver le compte' : 'Activer le compte'}
                    >
                      <span className="knob" />
                    </button>
                    <span className="muted small">{user.enabled ? ' Actif' : ' Désactivé'}</span>
                  </td>
                  <td>{fmtDay(user.createdAt)}</td>
                  <td className="right">
                    <button className="btn btn-ghost btn-sm" onClick={() => openEdit(user)}>
                      Modifier
                    </button>
                    <button className="btn btn-ghost btn-sm danger" onClick={() => remove(user)}>
                      Supprimer
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {modal && (
        <Modal
          title={modal.mode === 'create' ? 'Nouvel utilisateur' : `Modifier ${modal.user.fullName}`}
          onClose={() => setModal(null)}
        >
          <form onSubmit={save}>
            <label className="field">
              <span>Nom complet</span>
              <input
                value={form.fullName}
                onChange={(e) => setForm({ ...form, fullName: e.target.value })}
                required
              />
            </label>
            <label className="field">
              <span>E-mail</span>
              <input
                type="email"
                value={form.email}
                onChange={(e) => setForm({ ...form, email: e.target.value })}
                required
              />
            </label>
            <label className="field">
              <span>Rôle</span>
              <select value={form.role} onChange={(e) => setForm({ ...form, role: e.target.value })}>
                <option value="CLIENT">Client</option>
                <option value="AGENT">Agent SOFAC</option>
                <option value="ADMIN">Administrateur</option>
              </select>
            </label>
            <label className="field">
              <span>
                Mot de passe{' '}
                {modal.mode === 'edit' && <em className="muted">(laisser vide pour conserver)</em>}
              </span>
              <input
                type="password"
                value={form.password}
                onChange={(e) => setForm({ ...form, password: e.target.value })}
                minLength={modal.mode === 'create' ? 8 : undefined}
                required={modal.mode === 'create'}
                placeholder="8 caractères minimum"
              />
            </label>
            {modalError && <div className="alert">{modalError}</div>}
            <div className="modal-actions">
              <button type="button" className="btn btn-ghost" onClick={() => setModal(null)}>
                Annuler
              </button>
              <button type="submit" className="btn btn-primary" disabled={busy}>
                {busy ? <Spinner /> : 'Enregistrer'}
              </button>
            </div>
          </form>
        </Modal>
      )}
    </div>
  );
}
