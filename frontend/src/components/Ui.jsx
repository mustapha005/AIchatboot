import { STATUS } from '../meta.js';

export function Badge({ status }) {
  const s = STATUS[status] || { label: status, color: 'gray' };
  return <span className={`badge badge-${s.color}`}>{s.label}</span>;
}

export function RoleChip({ role }) {
  const labels = { ADMIN: 'Administrateur', AGENT: 'Agent SOFAC', CLIENT: 'Client' };
  return <span className={`chip chip-role-${role.toLowerCase()}`}>{labels[role] || role}</span>;
}

export function StatCard({ label, value, hint }) {
  return (
    <div className="card stat-card">
      <div className="stat-label">{label}</div>
      <div className="stat-value">{value}</div>
      {hint && <div className="stat-hint">{hint}</div>}
    </div>
  );
}

export function Modal({ title, children, onClose, width }) {
  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div
        className="modal"
        style={width ? { maxWidth: width } : undefined}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="modal-head">
          <h3>{title}</h3>
          <button className="icon-btn" onClick={onClose} aria-label="Fermer">
            ✕
          </button>
        </div>
        <div className="modal-body">{children}</div>
      </div>
    </div>
  );
}

export function Spinner() {
  return <span className="spinner" aria-label="Chargement" />;
}

export function EmptyState({ title, text }) {
  return (
    <div className="empty-state">
      <div className="empty-title">{title}</div>
      {text && <div className="muted">{text}</div>}
    </div>
  );
}

/** Affichage des champs d'un dossier, groupés selon le catalogue (meta). */
export function FieldGroups({ fields, meta, mask }) {
  if (!fields || Object.keys(fields).length === 0) {
    return <p className="muted">Aucun champ enregistré.</p>;
  }
  const catalog = meta && meta.fields ? meta.fields : [];
  const groups = [];
  const seen = new Set();
  catalog.forEach((spec) => {
    const value = fields[spec.key];
    if (value === undefined || value === null || value === '') return;
    seen.add(spec.key);
    let group = groups.find((g) => g.name === spec.group);
    if (!group) {
      group = { name: spec.group, items: [] };
      groups.push(group);
    }
    const shown = mask && spec.key === 'rib' ? mask(value) : value;
    group.items.push({ key: spec.key, label: spec.label, value: shown });
  });
  const extras = Object.entries(fields).filter(([key]) => !seen.has(key));
  if (extras.length > 0) {
    groups.push({
      name: 'Autres',
      items: extras.map(([key, value]) => ({ key, label: key, value })),
    });
  }
  return (
    <div className="field-groups">
      {groups.map((group) => (
        <div key={group.name} className="field-group">
          <div className="field-group-title">{group.name}</div>
          <dl>
            {group.items.map((item) => (
              <div key={item.key} className="field-row">
                <dt>{item.label}</dt>
                <dd>{item.value}</dd>
              </div>
            ))}
          </dl>
        </div>
      ))}
    </div>
  );
}
