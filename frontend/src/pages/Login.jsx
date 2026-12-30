import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth, roleHome } from '../auth.jsx';
import { Spinner } from '../components/Ui.jsx';

const DEMO_ACCOUNTS = [
  { label: 'Client', email: 'client@crediz.ma', password: 'Client@2026' },
  { label: 'Agent SOFAC', email: 'agent@crediz.ma', password: 'Agent@2026' },
  { label: 'Admin', email: 'admin@crediz.ma', password: 'Admin@2026' },
];

export default function Login() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const submit = async (e) => {
    if (e) e.preventDefault();
    setError('');
    setBusy(true);
    try {
      const user = await login(email.trim(), password);
      navigate(roleHome(user.role));
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="login-page">
      <div className="login-brand">
        <div className="brand brand-lg">
          <span className="brand-mark">C</span>
          <div>
            <div className="brand-name">CREDIZ</div>
            <div className="brand-sub">by SOFAC</div>
          </div>
        </div>
        <h1>
          Le crédit <em>100% en ligne</em>,<br />
          accompagné par l&apos;IA.
        </h1>
        <p>
          Décrivez votre projet à notre assistant, il constitue votre dossier pas à pas et le
          transmet à un conseiller SOFAC.
        </p>
        <p className="legal">
          Un crédit vous engage et doit être remboursé. Vérifiez vos capacités de remboursement
          avant de vous engager.
        </p>
      </div>

      <div className="login-panel">
        <form className="card login-card" onSubmit={submit}>
          <h2>Connexion</h2>
          <p className="muted">
            La création de compte est réservée à l&apos;administrateur CREDIZ.
          </p>
          <label className="field">
            <span>E-mail</span>
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="vous@exemple.com"
              required
            />
          </label>
          <label className="field">
            <span>Mot de passe</span>
            <input
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="••••••••"
              required
            />
          </label>
          {error && <div className="alert">{error}</div>}
          <button className="btn btn-primary btn-block" type="submit" disabled={busy}>
            {busy ? <Spinner /> : 'Se connecter'}
          </button>

          <div className="demo-box">
            <div className="demo-title">Comptes de démonstration</div>
            {DEMO_ACCOUNTS.map((account) => (
              <button
                type="button"
                key={account.email}
                className="demo-row"
                onClick={() => {
                  setEmail(account.email);
                  setPassword(account.password);
                }}
              >
                <strong>{account.label}</strong>
                <span className="mono">{account.email}</span>
              </button>
            ))}
          </div>
        </form>
      </div>
    </div>
  );
}
