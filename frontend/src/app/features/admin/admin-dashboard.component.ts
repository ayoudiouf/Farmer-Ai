import { Component, OnInit, OnDestroy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule, Router } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { Subscription, interval } from 'rxjs';
import {
  AdminService,
  GlobalStatsResponse,
  DailyStatItem,
  TransactionItem,
  ActiveSessionItem,
  LiveTrafficItem,
  RecentDiagnosticItem
} from '../../core/services/admin.service';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-admin-dashboard',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule],
  templateUrl: './admin-dashboard.component.html',
  styleUrls: ['./admin-dashboard.component.css']
})
export class AdminDashboardComponent implements OnInit, OnDestroy {
  stats: GlobalStatsResponse | null = null;
  periode: number = 30;
  chargement: boolean = true;
  chargementDiscret: boolean = false;
  erreur: string | null = null;
  
  // Onglets du Dashboard
  activeTab: 'vue-globale' | 'transactions' | 'direct' | 'diagnostics' = 'vue-globale';

  // Métrique du graphique quotidien
  activeChartMetric: 'visiteurs' | 'pagesVues' | 'inscriptions' | 'diagnostics' = 'visiteurs';

  // Rafraîchissement automatique et temps réel
  autoRefreshActive: boolean = true;
  derniereMiseAJour: string = '';
  private timerSub: Subscription | null = null;
  readonly refreshIntervalSeconds: number = 20;

  // Filtre et recherche dans les transactions
  rechercheTransaction: string = '';
  filtreStatutTransaction: string = 'TOUS';

  constructor(
    private adminService: AdminService,
    private authService: AuthService,
    private router: Router
  ) {}

  ngOnInit(): void {
    this.chargerStats(this.periode);
    this.demarrerAutoRefresh();
  }

  ngOnDestroy(): void {
    this.arreterAutoRefresh();
  }

  demarrerAutoRefresh(): void {
    this.arreterAutoRefresh();
    if (this.autoRefreshActive) {
      this.timerSub = interval(this.refreshIntervalSeconds * 1000).subscribe(() => {
        this.chargerStats(this.periode, true);
      });
    }
  }

  arreterAutoRefresh(): void {
    if (this.timerSub) {
      this.timerSub.unsubscribe();
      this.timerSub = null;
    }
  }

  toggleAutoRefresh(): void {
    this.autoRefreshActive = !this.autoRefreshActive;
    if (this.autoRefreshActive) {
      this.demarrerAutoRefresh();
      this.chargerStats(this.periode, true);
    } else {
      this.arreterAutoRefresh();
    }
  }

  actualiserMaintenant(): void {
    this.chargerStats(this.periode, true);
  }

  changerOnglet(onglet: 'vue-globale' | 'transactions' | 'direct' | 'diagnostics'): void {
    this.activeTab = onglet;
  }

  changerPeriode(jours: number): void {
    if (this.periode === jours && !this.erreur) return;
    this.periode = jours;
    this.chargerStats(jours);
  }

  chargerStats(jours: number, enArrierePlan: boolean = false): void {
    if (!enArrierePlan) {
      this.chargement = true;
    } else {
      this.chargementDiscret = true;
    }
    this.erreur = null;

    this.adminService.getStats(jours).subscribe({
      next: (data) => {
        this.stats = data;
        this.chargement = false;
        this.chargementDiscret = false;
        const now = new Date();
        this.derniereMiseAJour = now.toLocaleTimeString('fr-FR', {
          hour: '2-digit',
          minute: '2-digit',
          second: '2-digit'
        });
      },
      error: (err) => {
        this.chargement = false;
        this.chargementDiscret = false;
        if (err.status === 403) {
          this.erreur = "Accès refusé : vous devez posséder les privilèges Administrateur.";
        } else {
          this.erreur = "Impossible de récupérer les statistiques pour le moment. Veuillez réessayer.";
        }
      }
    });
  }

  // Filtrage des transactions PayDunya
  getTransactionsFiltrees(): TransactionItem[] {
    if (!this.stats || !this.stats.dernieresTransactions) return [];
    let list = this.stats.dernieresTransactions;

    if (this.filtreStatutTransaction !== 'TOUS') {
      list = list.filter(t => t.statut.toLowerCase() === this.filtreStatutTransaction.toLowerCase());
    }

    if (this.rechercheTransaction.trim()) {
      const q = this.rechercheTransaction.toLowerCase().trim();
      list = list.filter(t =>
        (t.referencePaiement && t.referencePaiement.toLowerCase().includes(q)) ||
        (t.utilisateurNom && t.utilisateurNom.toLowerCase().includes(q)) ||
        (t.telephoneMasque && t.telephoneMasque.toLowerCase().includes(q)) ||
        (t.plan && t.plan.toLowerCase().includes(q))
      );
    }
    return list;
  }

  setChartMetric(metric: 'visiteurs' | 'pagesVues' | 'inscriptions' | 'diagnostics'): void {
    this.activeChartMetric = metric;
  }

  getMaxDailyValue(): number {
    if (!this.stats || !this.stats.graphiquesParJour.length) return 10;
    const values = this.stats.graphiquesParJour.map(d => this.getDailyValue(d));
    const max = Math.max(...values);
    return max > 0 ? max : 10;
  }

  getDailyValue(item: DailyStatItem): number {
    switch (this.activeChartMetric) {
      case 'visiteurs': return item.visiteurs;
      case 'pagesVues': return item.pagesVues;
      case 'inscriptions': return item.inscriptions;
      case 'diagnostics': return item.diagnostics;
    }
  }

  getBarHeightPercentage(item: DailyStatItem): number {
    const max = this.getMaxDailyValue();
    const val = this.getDailyValue(item);
    return Math.round((val / max) * 100);
  }

  getShortDate(isoDate: string): string {
    if (!isoDate) return '';
    const parts = isoDate.split('-');
    if (parts.length === 3) {
      return `${parts[2]}/${parts[1]}`;
    }
    return isoDate;
  }

  formatHeure(isoDate: string): string {
    if (!isoDate) return '-';
    try {
      const d = new Date(isoDate);
      return d.toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit', second: '2-digit' });
    } catch {
      return isoDate;
    }
  }

  formatDateComplete(isoDate: string): string {
    if (!isoDate) return '-';
    try {
      const d = new Date(isoDate);
      return d.toLocaleDateString('fr-FR', { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' });
    } catch {
      return isoDate;
    }
  }

  deconnecter(): void {
    this.authService.logout().subscribe(() => {
      this.router.navigate(['/auth/login']);
    });
  }
}
