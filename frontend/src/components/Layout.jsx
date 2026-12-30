import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth.jsx';

const NAV = {
  CLIENT: [
    { to: '/chat', label: 'Assistant crédit', icon: '💬' },
    { to: '/mes-demandes', label: 'Mes demandes', icon: '📁' },
  ],
  AGENT: [
    { to: '/agent/dashboard', label: 'Tableau de bord', icon: '📊' },
    { to: '/agent/demandes', label: 'Demandes', icon: '📋' },
  ],
  ADMIN: [
    { to: '/admin/dashboard', label: 'Tableau de bord', icon: '📊' },
    { to: '/agent/demandes', label: 'Demandes', icon: '📋' },
    { to: '/admin/utilisateurs', label: 'Utilisateurs', icon: '👥' },
    { to: '/admin/rag', label: 'Base de connaissances', icon: '🧠' },
  ],
};

const ROLE_LABELS = { ADMIN: 'Administrateur', AGENT: 'Agent SOFAC', CLIENT: 'Client' };

export default function Layout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const links = NAV[user.role] || [];

  return (
    <div className="shell">
      <aside className="sidebar">
        <div className="brand">
          <span className="brand-mark">C</span>
          <div>
            <div className="brand-name">CREDIZ</div>
            <div className="brand-sub">by SOFAC</div>
          </div>
        </div>
        <nav className="sidebar-nav">
          {links.map((link) => (
            <NavLink
              key={link.to}
              to={link.to}
              className={({ isActive }) => 'nav-link' + (isActive ? ' active' : '')}
            >
              <span className="nav-icon">{link.icon}</span>
              {link.label}
            </NavLink>
          ))}
        </nav>
        <div className="sidebar-foot">
          <div className="me">
            <div className="me-name">{user.fullName}</div>
            <div className="me-role">{ROLE_LABELS[user.role] || user.role}</div>
          </div>
          <button
            className="btn btn-ghost btn-sm btn-block"
            onClick={() => {
              logout();
              navigate('/login');
            }}
          >
            Se déconnecter
          </button>
        </div>
      </aside>
      <main className="content">
        <Outlet />
      </main>
    </div>
  );
}
