import { Routes } from '@angular/router';
import { authGuard } from './core/guards/auth.guard';
import { adminGuard } from './core/guards/admin.guard';

export const routes: Routes = [
  { path: '', redirectTo: 'accueil', pathMatch: 'full' },

  {
    path: 'accueil',
    loadComponent: () =>
      import('./features/accueil/accueil.component').then(m => m.AccueilComponent)
  },
  {
    path: 'login',
    loadComponent: () =>
      import('./features/auth/login/login.component').then(m => m.LoginComponent)
  },
  {
    path: 'register',
    loadComponent: () =>
      import('./features/auth/register/register.component').then(m => m.RegisterComponent)
  },
  {
    path: 'mon-espace',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/dashboard/dashboard.component').then(m => m.DashboardComponent)
  },
  {
    path: 'dashboard',
    redirectTo: 'mon-espace',
    pathMatch: 'full'
  },
  {
    path: 'admin',
    canActivate: [adminGuard],
    loadComponent: () =>
      import('./features/admin/admin-dashboard.component').then(m => m.AdminDashboardComponent)
  },
  {
    path: 'admin/utilisateurs',
    canActivate: [adminGuard],
    loadComponent: () =>
      import('./features/admin/utilisateurs/admin-utilisateurs.component').then(m => m.AdminUtilisateursComponent)
  },
  {
    path: 'admin/utilisateurs/:id',
    canActivate: [adminGuard],
    loadComponent: () =>
      import('./features/admin/utilisateurs/admin-utilisateur-fiche.component').then(m => m.AdminUtilisateurFicheComponent)
  },
  {
    path: 'diagnostic',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/diagnostic/diagnostic.component').then(m => m.DiagnosticComponent)
  },
  {
    path: 'profil',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/profil/profil.component').then(m => m.ProfilComponent)
  },
  {
    path: 'historique',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/diagnostic/historique/historique.component').then(m => m.HistoriqueComponent)
  },
  {
    path: 'parametres',
    redirectTo: 'profil',
    pathMatch: 'full'
  },
  {
    path: 'a-propos',
    loadComponent: () =>
      import('./features/a-propos/a-propos.component').then(m => m.AProposComponent)
  },
  {
    path: 'conditions',
    loadComponent: () =>
      import('./features/conditions/conditions.component').then(m => m.ConditionsComponent)
  },

  {
    path: 'abonnement/succes',
    data: { statut: 'succes' },
    loadComponent: () =>
      import('./features/abonnement/retour-paiement.component').then(m => m.RetourPaiementComponent)
  },
  {
    path: 'abonnement/annule',
    data: { statut: 'annule' },
    loadComponent: () =>
      import('./features/abonnement/retour-paiement.component').then(m => m.RetourPaiementComponent)
  },

  { path: '**', redirectTo: 'accueil' }
];
