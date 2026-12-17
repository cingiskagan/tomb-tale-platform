import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { Subject, of } from 'rxjs';
import { CharacterDetail, Player, PlayerService, ProgressKind } from '../../core/api';
import { NotificationService } from '../../core/ui';
import { PlayerStatsDialogComponent } from './player-stats-dialog.component';

const CHARACTER = { publicId: 'c-1', name: 'Aria', characterLevel: 3, createdAt: '' };
const PLAYER: Player = { publicId: 'p-1', displayName: 'Ayla', profileIcon: '', characters: [CHARACTER], createdAt: '' };
const DETAIL: CharacterDetail = {
  ...CHARACTER,
  progress: [
    { kind: ProgressKind.WEAPON_TYPE, code: 'STAFF', experiencePoints: 500, level: 3 },
    { kind: ProgressKind.SKILL, code: 'HEAL', experiencePoints: 20, level: 2 },
  ],
  loadout: { firstPassive: null, secondPassive: null, freeSlot: null },
};

describe('PlayerStatsDialogComponent', () => {
  let playerService: jasmine.SpyObj<PlayerService>;
  let notifications: jasmine.SpyObj<NotificationService>;
  let fixture: ComponentFixture<PlayerStatsDialogComponent>;
  let dialog: PlayerStatsDialogComponent;

  beforeEach(() => {
    playerService = jasmine.createSpyObj<PlayerService>('PlayerService', ['listCharacters', 'updateCharacterStats']);
    playerService.listCharacters.and.returnValue(of([DETAIL]));
    playerService.updateCharacterStats.and.returnValue(of(DETAIL));
    notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['error', 'success']);
    TestBed.configureTestingModule({
      imports: [PlayerStatsDialogComponent],
      providers: [
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
        { provide: PlayerService, useValue: playerService },
        { provide: NotificationService, useValue: notifications },
      ],
    });
    fixture = TestBed.createComponent(PlayerStatsDialogComponent);
    dialog = fixture.componentInstance;
  });

  afterEach(() => fixture.destroy());

  async function open() {
    dialog.player = PLAYER;
    dialog.visible = true;
    await fixture.whenStable();
    fixture.detectChanges();
  }

  function addRow(kind: ProgressKind, code: string) {
    dialog.addForm.setValue({ kind, code });
    dialog.addRow();
  }

  it('lists the rows the character has and shows the level and the warning', async () => {
    await open();

    expect(playerService.listCharacters).toHaveBeenCalledWith('p-1');
    expect(document.querySelectorAll('.progress-row').length).toBe(2);
    expect(document.querySelector('.progress-row .code')?.textContent).toBe('STAFF');
    expect(document.querySelector('#character-level')?.textContent).toBe('3');
    expect(document.querySelector('.warning')?.textContent).toContain('can come back');
  });

  it('sends the edited and the added rows', async () => {
    await open();
    dialog.rows.at(1).patchValue({ experiencePoints: 90, level: 4 });
    addRow(ProgressKind.PASSIVE, 'IRON_BODY');

    await dialog.save();

    expect(playerService.updateCharacterStats).toHaveBeenCalledWith('p-1', 'c-1', {
      progress: [
        { kind: ProgressKind.SKILL, code: 'HEAL', experiencePoints: 90, level: 4 },
        { kind: ProgressKind.PASSIVE, code: 'IRON_BODY', experiencePoints: 0, level: 1 },
      ],
    });
  });

  it('saves nothing until a row differs from the one read', async () => {
    await open();
    expect(dialog.canSave).toBeFalse();

    dialog.rows.at(0).patchValue({ experiencePoints: 600 });
    dialog.rows.at(0).patchValue({ experiencePoints: 500 });

    expect(dialog.canSave).toBeFalse();
    await dialog.save();
    expect(playerService.updateCharacterStats).not.toHaveBeenCalled();
  });

  it('upper-cases a typed code and adds it', async () => {
    await open();
    dialog.addForm.patchValue({ kind: ProgressKind.WEAPON_TYPE, code: 'one_handed_melee' });
    dialog.upcase();
    dialog.addRow();

    expect(dialog.rows.at(2).getRawValue().code).toBe('ONE_HANDED_MELEE');
  });

  it('refuses a kind and code that is already listed', async () => {
    await open();
    dialog.addForm.setValue({ kind: ProgressKind.SKILL, code: 'HEAL' });
    fixture.detectChanges();

    expect(dialog.addForm.errors).toEqual({ duplicate: true });
    expect(document.querySelector('#duplicate')).not.toBeNull();
    dialog.addRow();
    expect(dialog.rows.length).toBe(2);
  });

  it('refuses a code that is not upper case with underscores', async () => {
    await open();
    dialog.addForm.setValue({ kind: ProgressKind.SKILL, code: '1bad code' });

    expect(dialog.addForm.controls.code.errors?.['pattern']).toBeTruthy();
    dialog.addRow();
    expect(dialog.rows.length).toBe(2);
  });

  it('does not save a level below 1', async () => {
    await open();
    dialog.rows.at(0).patchValue({ level: 0 });

    expect(dialog.canSave).toBeFalse();
    await dialog.save();
    expect(playerService.updateCharacterStats).not.toHaveBeenCalled();
  });

  it('takes the character level from the highest weapon type level', async () => {
    await open();
    addRow(ProgressKind.WEAPON_TYPE, 'BOW');
    dialog.rows.at(2).patchValue({ level: 7 });

    expect(dialog.characterLevel).toBe(7);
  });

  it('adds no row until the character is read, then checks a typed one against the read rows', async () => {
    const answer = new Subject<CharacterDetail[]>();
    playerService.listCharacters.and.returnValue(answer);
    dialog.player = PLAYER;
    dialog.visible = true;
    addRow(ProgressKind.SKILL, 'HEAL');
    expect(dialog.rows.length).toBe(0);

    answer.next([DETAIL]);
    answer.complete();
    await fixture.whenStable();

    expect(dialog.addForm.errors).toEqual({ duplicate: true });
    dialog.addRow();
    expect(dialog.rows.length).toBe(2);
  });

  it('drops a load that answers after the dialog closed', async () => {
    const late = new Subject<CharacterDetail[]>();
    playerService.listCharacters.and.returnValue(late);
    dialog.player = PLAYER;
    dialog.visible = true;
    dialog.close();
    late.next([DETAIL]);
    late.complete();
    await fixture.whenStable();

    expect(dialog.rows.length).toBe(0);
  });
});
