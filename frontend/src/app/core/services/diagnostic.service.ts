import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

export interface Diagnostic {
  id: number;
  cultureConcernee: string;
  maladieDetectee: string;
  indiceConfiance: number;
  recommandation: string;
  photoEndpoint: string;
  dateAnalyse: string;
}

@Injectable({ providedIn: 'root' })
export class DiagnosticService {
  private readonly apiUrl = `${environment.apiUrl}/diagnostics`;

  constructor(private http: HttpClient) {}

  analyserPhoto(photo: File, culture: string, guestDeviceId?: string): Observable<Diagnostic> {
    const formData = new FormData();
    formData.append('photo', photo);
    formData.append('culture', culture);

    let headers = new HttpHeaders();
    if (guestDeviceId) {
      headers = headers.set('X-Guest-Device-Id', guestDeviceId);
    }

    return this.http.post<Diagnostic>(`${this.apiUrl}/analyser`, formData, { headers });
  }

  mesDiagnostics(): Observable<Diagnostic[]> {
    return this.http.get<Diagnostic[]>(`${this.apiUrl}/mes-diagnostics`);
  }

  mesDiagnosticsInvite(guestDeviceId: string): Observable<Diagnostic[]> {
    const headers = new HttpHeaders().set('X-Guest-Device-Id', guestDeviceId);
    return this.http.get<Diagnostic[]>(`${this.apiUrl}/mes-diagnostics/invite`, { headers });
  }

  getPhotoBlob(diagnosticId: number, guestDeviceId?: string): Observable<Blob> {
    let headers = new HttpHeaders();
    if (guestDeviceId) {
      headers = headers.set('X-Guest-Device-Id', guestDeviceId);
    }
    return this.http.get(`${this.apiUrl}/${diagnosticId}/photo`, {
      headers,
      responseType: 'blob'
    });
  }
}
