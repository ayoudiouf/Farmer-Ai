import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { of } from 'rxjs';
import { catchError, map } from 'rxjs/operators';
import { AuthService } from '../services/auth.service';

export const adminGuard: CanActivateFn = () => {
  const authService = inject(AuthService);
  const router = inject(Router);

  // Vérification de sécurité stricte auprès du serveur (pas seulement en localStorage)
  return authService.getProfile().pipe(
    map((profile) => {
      if (profile && profile.role === 'ADMIN') {
        return true;
      }
      router.navigate(['/accueil']);
      return false;
    }),
    catchError(() => {
      router.navigate(['/accueil']);
      return of(false);
    })
  );
};
