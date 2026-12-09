import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { Subject, Subscription } from 'rxjs';
import { debounceTime, distinctUntilChanged } from 'rxjs/operators';
import {
  AdminService,
  PageResponse,
  RoleUtilisateur,
  UtilisateurListeItem
} from '../../../core/services/admin.service';
import { AuthService } from '../../../core/services/auth.service';
import { formatDate, libelleRole } from './admin-format';

@Component({
  selector: 'app-admin-utilisateurs',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule],
  templateUrl: './admin-utilisateurs.component.html',
  styleUrls: ['../admin-dashboard.component.css', './admin-utilisateurs.component.css']
})
export class AdminUtilisateursComponent implements OnInit, OnDestroy {
  readonly taille = 20;

  resultat: PageResponse<UtilisateurListeItem> | null = null;
  chargement = true;
  erreur: string | null = null;

  // Filtres (synchronisés avec l'URL pour que « Retour à la liste » garde le contexte)
  recherche = '';
  role: RoleUtilisateur | '' = '';
  abonne: 'true' | 'false' | '' = '';
  page = 0;
  filtresOuverts = false;

  readonly formatDate = formatDate;
  readonly libelleRole = libelleRole;

  private recherche$ = new Subject<string>();
  private subs: Subscription[] = [];
  private requete: Subscription | null = null;

  constructor(
    private adminService: AdminService,
    private authService: AuthService,
    private route: ActivatedRoute,
    private router: Router
  ) {}

  ngOnInit(): void {
    const qp = this.route.snapshot.queryParamMap;
    this.recherche = qp.get('q') ?? '';
    const role = qp.get('role');
    this.role = role === 'AGRICULTEUR' || role === 'COOPERATIVE' || role === 'ADMIN' ? role : '';
    const abonne = qp.get('abonne');
    this.abonne = abonne === 'true' || abonne === 'false' ? abonne : '';
    this.page = Math.max(0, Number(qp.get('page')) || 0);
    this.filtresOuverts = this.nombreFiltresActifs > 0;

    this.subs.push(
      this.recherche$.pipe(debounceTime(350), distinctUntilChanged()).subscribe(() => {
        this.page = 0;
        this.charger();
      })
    );
    this.charger();
  }

  ngOnDestroy(): void {
    this.subs.forEach(s => s.unsubscribe());
    this.requete?.unsubscribe();
  }

  get nombreFiltresActifs(): number {
    return (this.recherche.trim() ? 1 : 0) + (this.role ? 1 : 0) + (this.abonne ? 1 : 0);
  }

  onRecherche(valeur: string): void {
    this.recherche = valeur;
    this.recherche$.next(valeur.trim());
  }

  onFiltre(): void {
    this.page = 0;
    this.charger();
  }

  reinitialiser(): void {
    this.recherche = '';
    this.role = '';
    this.abonne = '';
    this.page = 0;
    this.recherche$.next('');
    this.charger();
  }

  allerPage(page: number): void {
    if (!this.resultat || page < 0 || page >= this.resultat.totalPages) return;
    this.page = page;
    this.charger();
  }

  ouvrirFiche(u: UtilisateurListeItem): void {
    this.router.navigate(['/admin/utilisateurs', u.id], { queryParams: this.queryParams() });
  }

  charger(): void {
    this.chargement = true;
    this.erreur = null;
    this.router.navigate([], { relativeTo: this.route, queryParams: this.queryParams(), replaceUrl: true });

    this.requete?.unsubscribe();
    this.requete = this.adminService.getUtilisateurs({
      q: this.recherche,
      role: this.role,
      abonne: this.abonne,
      page: this.page,
      taille: this.taille
    }).subscribe({
      next: (res) => {
        this.resultat = res;
        this.chargement = false;
      },
      error: (err) => {
        this.chargement = false;
        this.erreur = err?.status === 403
          ? 'Accès refusé : vous devez posséder les privilèges Administrateur.'
          : 'Impossible de charger la liste des utilisateurs pour le moment. Veuillez réessayer.';
      }
    });
  }

  deconnecter(): void {
    this.authService.logout().subscribe(() => this.router.navigate(['/login']));
  }

  private queryParams(): Record<string, string | number | null> {
    return {
      q: this.recherche.trim() || null,
      role: this.role || null,
      abonne: this.abonne || null,
      page: this.page > 0 ? this.page : null
    };
  }
}
