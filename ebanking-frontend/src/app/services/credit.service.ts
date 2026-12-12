import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';

import { environment } from '../../environments/environment.development';
import { CreditRequest, CreditStats, CreditStatus, NewCreditRequest } from '../models/credit.model';

@Injectable({
  providedIn: 'root',
})
export class CreditService {
  private readonly http = inject(HttpClient);

  private readonly apiUrl = `${environment.apiUrl}/credits`;

  submit(request: NewCreditRequest): Observable<CreditRequest> {
    return this.http.post<CreditRequest>(this.apiUrl, request);
  }

  discordLinkCode(): Observable<{ code: string }> {
    return this.http.post<{ code: string }>(`${this.apiUrl}/discord/link-code`, {});
  }

  getMine(): Observable<CreditRequest[]> {
    return this.http.get<CreditRequest[]>(`${this.apiUrl}/me`);
  }

  getAll(status?: CreditStatus): Observable<CreditRequest[]> {
    let params = new HttpParams();
    if (status) params = params.set('status', status);
    return this.http.get<CreditRequest[]>(this.apiUrl, { params });
  }

  decide(reference: string, approved: boolean, reason: string): Observable<CreditRequest> {
    return this.http.post<CreditRequest>(`${this.apiUrl}/${reference}/decision`, {
      approved,
      reason,
    });
  }

  getStats(from?: string, to?: string): Observable<CreditStats> {
    let params = new HttpParams();
    if (from) params = params.set('from', from);
    if (to) params = params.set('to', to);
    return this.http.get<CreditStats>(`${this.apiUrl}/stats`, { params });
  }
}
