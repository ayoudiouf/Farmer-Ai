import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, switchMap, throwError } from 'rxjs';
import { AuthService } from '../services/auth.service';

const ROUTES_PUBLIQUES = ['/accueil', '/diagnostic', '/a-propos', '/conditions', '/login', '/register'];

export const jwtInterceptor: HttpInterceptorFn = (req, next) => {
  const authService = inject(AuthService);
  const router = inject(Router);

  const token = authService.getToken();

  let authReq = req;
  if (token) {
    authReq = req.clone({
      setHeaders: { Authorization: `Bearer ${token}` }
    });
  }

  return next(authReq).pipe(
    catchError((error: any) => {
      if (error instanceof HttpErrorResponse && error.status === 401) {
        // Si l'échec survient sur les endpoints d'authentification eux-mêmes, ne pas boucler
        if (req.url.includes('/auth/refresh') || req.url.includes('/auth/login') || req.url.includes('/auth/otp/verifier') || req.url.includes('/auth/google')) {
          authService.clearLocalSession();
          return throwError(() => error);
        }

        // Appel direct au verrou centralisé dans AuthService :
        // Un seul appel HTTP partagé, toutes les requêtes en 401 attendent et rejouent,
        // et en cas d'échec toutes reçoivent l'erreur sans duplication.
        return authService.refreshToken().pipe(
          switchMap((session) => {
            return next(req.clone({
              setHeaders: { Authorization: `Bearer ${session.token}` }
            }));
          }),
          catchError((refreshErr) => {
            const currentUrl = router.url;
            const estRoutePublique = ROUTES_PUBLIQUES.some(p => currentUrl.startsWith(p));
            if (!estRoutePublique) {
              router.navigate(['/login']);
            }
            return throwError(() => refreshErr);
          })
        );
      }

      return throwError(() => error);
    })
  );
};
