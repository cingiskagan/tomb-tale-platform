import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { Player, PlayerService } from '../../core/api';
import { NotificationService } from '../../core/ui';
import { MyProfileComponent } from './my-profile.component';

const PLAYER: Player = {
  publicId: 'p-1',
  displayName: 'Ayla',
  profileIcon: '',
  characters: [{ publicId: 'c-1', name: 'Aria', characterLevel: 12, createdAt: '' }],
  createdAt: '',
};

describe('MyProfileComponent', () => {
  it('shows the character level and no experience', () => {
    const playerService = jasmine.createSpyObj<PlayerService>('PlayerService', ['getMyProfile']);
    playerService.getMyProfile.and.returnValue(of(PLAYER));
    TestBed.configureTestingModule({
      imports: [MyProfileComponent],
      providers: [
        { provide: PlayerService, useValue: playerService },
        { provide: NotificationService, useValue: jasmine.createSpyObj('NotificationService', ['error', 'success']) },
      ],
    });
    const fixture = TestBed.createComponent(MyProfileComponent);
    fixture.detectChanges();

    const text: string = fixture.nativeElement.textContent;
    expect(fixture.nativeElement.querySelector('.stat-value')?.textContent?.trim()).toBe('12');
    expect(text).not.toContain('Experience');
    fixture.destroy();
  });
});
