import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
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

@Injectable({ providedIn: 'root' })
export class AdminService {
  private readonly apiUrl = `${environment.apiUrl}/admin`;

  constructor(private http: HttpClient) {}

  getStats(period: number = 30): Observable<GlobalStatsResponse> {
    return this.http.get<GlobalStatsResponse>(`${this.apiUrl}/stats?period=${period}`);
  }
}
