import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { RUNTIME_CONFIG } from '../config';
import { Player, PlayerFilterRequest, UpdateCharacterStatsRequest, UpdateMyProfileRequest, CharacterDetail } from './player.models';
import { PagedResponse } from './common.model';

@Injectable({ providedIn: 'root' })
export class PlayerService {
    private readonly http = inject(HttpClient);
    private readonly baseUrl = `${inject(RUNTIME_CONFIG).apiBaseUrl}/api/v1/players`;

    listPlayers(
        filter: PlayerFilterRequest,
        page = 0,
        size = 20,
        sort?: string
    ): Observable<PagedResponse<Player>> {
        let params = new HttpParams().set('page', page).set('size', size);
        if (sort) params = params.set('sort', sort);
        if (filter.displayName) params = params.set('displayName', filter.displayName);

        return this.http.get<PagedResponse<Player>>(this.baseUrl, { params });
    }

    /** POST, because the first call creates the profile. */
    getMyProfile(): Observable<Player> {
        return this.http.post<Player>(`${this.baseUrl}/me`, null);
    }

    updateMyProfile(request: UpdateMyProfileRequest): Observable<Player> {
        return this.http.patch<Player>(`${this.baseUrl}/me`, request);
    }

    listCharacters(publicId: string): Observable<CharacterDetail[]> {
        return this.http.get<CharacterDetail[]>(`${this.baseUrl}/${publicId}/characters`);
    }

    updateCharacterStats(publicId: string, characterPublicId: string, request: UpdateCharacterStatsRequest): Observable<CharacterDetail> {
        return this.http.patch<CharacterDetail>(`${this.baseUrl}/${publicId}/characters/${characterPublicId}/stats`, request);
    }
}
