import { TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { of } from 'rxjs';
import { Player, PlayerService } from '../../core/api';
import { AuthService } from '../../core/auth';
import { RUNTIME_CONFIG } from '../../core/config';
import { NotificationService } from '../../core/ui';
import { PlayerListComponent } from './player-list.component';

const PLAYER: Player = {
  publicId: 'p-1',
  displayName: 'Ayla',
  profileIcon: '',
  characters: [{ publicId: 'c-1', name: 'Aria', characterLevel: 12, createdAt: '' }],
  createdAt: '',
};

describe('PlayerListComponent', () => {
  it('shows the character level and no XP column', async () => {
    const playerService = jasmine.createSpyObj<PlayerService>('PlayerService', ['listPlayers']);
    playerService.listPlayers.and.returnValue(
      of({ content: [PLAYER], page: { number: 0, size: 20, totalElements: 1, totalPages: 1 } }),
    );
    TestBed.configureTestingModule({
      imports: [PlayerListComponent],
      providers: [
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
        { provide: PlayerService, useValue: playerService },
        {
          provide: RUNTIME_CONFIG,
          useValue: { issuerUri: 'http://issuer.test', clientId: 'portal', apiBaseUrl: 'http://api.test', production: false },
        },
        { provide: AuthService, useValue: { hasAnyRole: () => false } },
        { provide: NotificationService, useValue: jasmine.createSpyObj('NotificationService', ['error']) },
      ],
    });
    const fixture = TestBed.createComponent(PlayerListComponent);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const headers = Array.from(fixture.nativeElement.querySelectorAll('th')).map((th) => (th as HTMLElement).textContent?.trim());
    expect(headers).toContain('Level');
    expect(headers).not.toContain('XP');
    expect(fixture.nativeElement.querySelector('tr.mat-mdc-row')?.textContent).toContain('12');
    fixture.destroy();
  });
});
