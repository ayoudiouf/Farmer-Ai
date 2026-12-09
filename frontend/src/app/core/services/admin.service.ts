import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

export interface KpiStats {
  visiteursUniques: number;
  visiteursJour: number;
  pagesVues: number;
  utilisateursInscritsTotal: number;
  nouveauxInscrits: number;
  diagnosticsPhoto: number;
  questionsPosees: number;
  sessionsUssd: number;
  utilisateursEnLigne: number;
}

export interface FinancialStats {
  revenuTotalFcfa: number;
  revenuPeriodeFcfa: number;
  abonnementsActifs: number;
  abonnementsTotal: number;
}

export interface TransactionItem {
  id: number;
  referencePaiement: string;
  utilisateurNom: string;
  telephoneMasque: string;
  plan: string;
  montantFcfa: number;
  statut: string;
  datePaiement: string;
  dateFin: string;
}

export interface ActiveSessionItem {
  userId: number;
  nomComplet: string;
  telephoneMasque: string;
  role: string;
  derniereConnexion: string;
  enLigne: boolean;
}

export interface LiveTrafficItem {
  id: number;
  visitorIdMasque: string;
  path: string;
  dateVisite: string;
}

export interface RecentDiagnosticItem {
  id: number;
  culture: string;
  maladie: string;
  certitude: number;
  utilisateurNom: string;
  dateAnalyse: string;
}

export interface DailyStatItem {
  date: string;
  visiteurs: number;
  pagesVues: number;
  inscriptions: number;
  diagnostics: number;
}

export interface RankingItem {
  cle: string;
  total: number;
}

export interface ClassementsStats {
  topPages: RankingItem[];
  topCultures: RankingItem[];
  topMaladies: RankingItem[];
  topRegions: RankingItem[];
}

export interface RecentUserItem {
  id: number;
  telephoneMasque: string;
  email: string | null;
  nomComplet: string;
  region: string;
  role: string;
  dateCreation: string;
}

export interface GlobalStatsResponse {
  periodeJours: number;
  kpis: KpiStats;
  finance: FinancialStats;
  graphiquesParJour: DailyStatItem[];
  classements: ClassementsStats;
  dernieresInscriptions: RecentUserItem[];
  dernieresTransactions: TransactionItem[];
  utilisateursConnectes: ActiveSessionItem[];
  fluxTraficEnDirect: LiveTrafficItem[];
  derniersDiagnostics: RecentDiagnosticItem[];
}

// ---------- Vue admin « Utilisateurs » ----------
// Le téléphone n'est jamais transmis en clair : seul telephoneMasque existe côté API.

export interface PageResponse<T> {
  contenu: T[];
  page: number;
  taille: number;
  totalElements: number;
  totalPages: number;
}

export type RoleUtilisateur = 'AGRICULTEUR' | 'COOPERATIVE' | 'ADMIN';

export interface UtilisateurListeItem {
  id: number;
  nomComplet: string;
  telephoneMasque: string | null;
  email: string | null;
  region: string | null;
  culturePrincipale: string | null;
  role: RoleUtilisateur;
  dateInscription: string;
  derniereConnexion: string | null;
  abonne: boolean;
  planActif: string | null;
}

export interface ProfilUtilisateur {
  id: number;
  nomComplet: string;
  telephoneMasque: string | null;
  email: string | null;
  typeCompte: string;
  region: string | null;
  culturePrincipale: string | null;
  langue: string | null;
  role: RoleUtilisateur;
  dateInscription: string;
  derniereConnexion: string | null;
}

export interface PaiementItem {
  id: number;
  referencePaiement: string;
  plan: string | null;
  montantFcfa: number | null;
  statut: string;
  dateDebut: string | null;
  dateFin: string | null;
}

export interface DiagnosticUtilisateurItem {
  id: number;
  culture: string | null;
  maladie: string | null;
  certitude: number | null;
  dateAnalyse: string;
}

export interface QuestionItem {
  id: number;
  canal: string;
  langue: string | null;
  dateQuestion: string;
}

export interface SessionUssdItem {
  id: number;
  canal: string;
  dateSession: string;
}

export interface UtilisateurDetail {
  profil: ProfilUtilisateur;
  abonnementCourant: PaiementItem | null;
  paiements: PaiementItem[];
  derniersDiagnostics: DiagnosticUtilisateurItem[];
  dernieresQuestions: QuestionItem[];
  dernieresSessionsUssd: SessionUssdItem[];
  totaux: { diagnostics: number; questions: number; sessionsUssd: number; paiements: number };
}

export interface FiltresUtilisateurs {
  q?: string;
  role?: RoleUtilisateur | '';
  abonne?: 'true' | 'false' | '';
  page?: number;
  taille?: number;
}

@Injectable({ providedIn: 'root' })
export class AdminService {
  private readonly apiUrl = `${environment.apiUrl}/admin`;

  constructor(private http: HttpClient) {}

  getStats(period: number = 30): Observable<GlobalStatsResponse> {
    return this.http.get<GlobalStatsResponse>(`${this.apiUrl}/stats?period=${period}`);
  }

  getUtilisateurs(filtres: FiltresUtilisateurs): Observable<PageResponse<UtilisateurListeItem>> {
    let params = new HttpParams()
      .set('page', String(filtres.page ?? 0))
      .set('taille', String(filtres.taille ?? 20));
    if (filtres.q && filtres.q.trim()) params = params.set('q', filtres.q.trim());
    if (filtres.role) params = params.set('role', filtres.role);
    if (filtres.abonne) params = params.set('abonne', filtres.abonne);
    return this.http.get<PageResponse<UtilisateurListeItem>>(`${this.apiUrl}/utilisateurs`, { params });
  }

  getUtilisateur(id: number): Observable<UtilisateurDetail> {
    return this.http.get<UtilisateurDetail>(`${this.apiUrl}/utilisateurs/${id}`);
  }
}
