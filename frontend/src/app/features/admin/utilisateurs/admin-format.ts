/** Utilitaires d'affichage partagés par les écrans admin « Utilisateurs » (libellés en français). */

const LIBELLES_STATUT: Record<string, string> = {
  actif: 'Actif',
  en_attente: 'En attente',
  expire: 'Expiré',
  echoue: 'Échoué'
};

const LIBELLES_ROLE: Record<string, string> = {
  AGRICULTEUR: 'Agriculteur',
  COOPERATIVE: 'Coopérative',
  ADMIN: 'Administrateur'
};

export function libelleStatut(statut: string | null | undefined): string {
  if (!statut) return 'Inconnu';
  return LIBELLES_STATUT[statut.toLowerCase()] ?? statut;
}

export function classeStatut(statut: string | null | undefined): string {
  switch ((statut || '').toLowerCase()) {
    case 'actif': return 'status-actif';
    case 'en_attente': return 'status-pending';
    case 'expire': return 'status-expired';
    case 'echoue': return 'status-failed';
    default: return '';
  }
}

export function libelleRole(role: string | null | undefined): string {
  if (!role) return '—';
  return LIBELLES_ROLE[role] ?? role;
}

export function formatDate(iso: string | null | undefined, avecHeure = true): string {
  if (!iso) return '—';
  const d = new Date(iso);
  if (isNaN(d.getTime())) return iso;
  return avecHeure
    ? d.toLocaleDateString('fr-FR', { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' })
    : d.toLocaleDateString('fr-FR', { day: '2-digit', month: 'short', year: 'numeric' });
}
