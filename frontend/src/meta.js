import { useEffect, useState } from 'react';
import { api } from './api.js';

export const STATUS = {
  SUBMITTED: { label: 'Soumise', color: 'blue' },
  IN_REVIEW: { label: 'En cours de traitement', color: 'amber' },
  DOCS_PENDING: { label: 'Documents en attente', color: 'amber' },
  APPROVED: { label: 'Validée', color: 'green' },
  REJECTED: { label: 'Rejetée', color: 'red' },
  CANCELLED: { label: 'Annulée', color: 'gray' },
  EXECUTED: { label: 'Exécutée', color: 'green' },
};

export const statusLabel = (status) => (STATUS[status] ? STATUS[status].label : status);

export const fmtMoney = (n) =>
  n === null || n === undefined ? '—' : `${Number(n).toLocaleString('fr-MA')} DH`;

export const fmtDate = (iso) =>
  iso ? new Date(iso).toLocaleString('fr-MA', { dateStyle: 'medium', timeStyle: 'short' }) : '—';

export const fmtDay = (iso) =>
  iso ? new Date(iso).toLocaleDateString('fr-MA', { dateStyle: 'medium' }) : '—';

export const maskRib = (value) =>
  value && value.length === 24 ? `•••• •••• •••• ${value.slice(-4)}` : value;

let metaCache = null;

export function useMeta() {
  const [meta, setMeta] = useState(metaCache);
  useEffect(() => {
    if (metaCache) return;
    api
      .get('/api/meta')
      .then((m) => {
        metaCache = m;
        setMeta(m);
      })
      .catch(() => {});
  }, []);
  return meta;
}
