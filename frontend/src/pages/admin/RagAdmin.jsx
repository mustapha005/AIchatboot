import { useEffect, useState } from 'react';
import { api } from '../../api.js';
import { StatCard, Spinner } from '../../components/Ui.jsx';

export default function RagAdmin() {
  const [stats, setStats] = useState(null);
  const [error, setError] = useState('');
  const [reindexing, setReindexing] = useState(false);
  const [message, setMessage] = useState('');
  const [query, setQuery] = useState('');
  const [results, setResults] = useState(null);
  const [searching, setSearching] = useState(false);

  const load = async () => {
    try {
      setStats(await api.get('/api/admin/rag/stats'));
    } catch (err) {
      setError(err.message);
    }
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const reindex = async () => {
    setReindexing(true);
    setMessage('');
    setError('');
    try {
      const result = await api.post('/api/admin/rag/reindex');
      setMessage(`Réindexation terminée : ${result.chunks} chunks (${result.embedded} avec embeddings).`);
      await load();
    } catch (err) {
      setError(err.message);
    } finally {
      setReindexing(false);
    }
  };

  const search = async (e) => {
    if (e) e.preventDefault();
    if (!query.trim()) return;
    setSearching(true);
    setError('');
    try {
      setResults(await api.post('/api/admin/rag/search', { query: query.trim() }));
    } catch (err) {
      setError(err.message);
    } finally {
      setSearching(false);
    }
  };

  return (
    <div className="page">
      <header className="page-head">
        <div>
          <h2>Base de connaissances (RAG)</h2>
          <p className="muted">
            Documents PDF ingérés, découpés en fragments, vectorisés et interrogés par l&apos;agent IA.
          </p>
        </div>
        <button className="btn btn-primary" onClick={reindex} disabled={reindexing}>
          {reindexing ? <Spinner /> : 'Réindexer les documents'}
        </button>
      </header>

      {error && <div className="alert">{error}</div>}
      {message && <div className="alert alert-success">{message}</div>}

      {stats && (
        <div className="cards-row">
          <StatCard label="Fragments indexés" value={stats.chunks} />
          <StatCard label="Documents" value={stats.documents} />
          <StatCard
            label="Embeddings"
            value={stats.embeddingsEnabled ? `${stats.embeddedChunks}/${stats.chunks}` : 'Mode lexical'}
            hint={stats.embeddings}
          />
          <StatCard
            label="Modèle conversationnel"
            value={stats.llmConfigured ? 'Configuré' : 'Non configuré'}
            hint={stats.llmProvider}
          />
        </div>
      )}

      <div className="card">
        <h3>Tester la recherche</h3>
        <p className="muted small">
          Vérifiez quels passages seraient injectés dans le prompt de l&apos;agent pour une question donnée.
        </p>
        <form className="toolbar" onSubmit={search}>
          <input
            className="input grow"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Ex. : chno homa les documents li khassni pour un crédit auto ?"
          />
          <button className="btn btn-primary" type="submit" disabled={searching}>
            {searching ? <Spinner /> : 'Rechercher'}
          </button>
        </form>

        {results && (
          <div className="search-results">
            {results.length === 0 && <p className="muted">Aucun résultat.</p>}
            {results.map((hit, index) => (
              <div key={index} className="search-hit">
                <div className="search-hit-head">
                  <strong>{hit.title}</strong>
                  <span className="mono muted small">{hit.score}</span>
                </div>
                <div className="score-bar">
                  <div
                    className="score-fill"
                    style={{ width: `${Math.min(100, Math.round(hit.score * 100))}%` }}
                  />
                </div>
                <p className="muted small">{hit.excerpt}</p>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
