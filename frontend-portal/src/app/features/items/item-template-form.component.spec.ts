import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { Subject, of, throwError } from 'rxjs';
import { ItemCatalogService, ItemTemplateResponse, ItemType, WeaponType } from '../../core/api';
import { ItemTemplateFormComponent } from './item-template-form.component';

function aTemplate(name: string, version: number, publicId = 't-1'): ItemTemplateResponse {
  return {
    publicId,
    code: 'SWORD_IRON',
    name,
    itemType: ItemType.ONE_HANDED_WEAPON,
    weaponType: WeaponType.ONE_HANDED_MELEE,
    minLevel: 6,
    maxStackSize: 1,
    price: 150,
    baseStats: { DAMAGE: 12 },
    assetKey: 'Items/SwordIron',
    iconHash: null,
    itemSetId: null,
    retired: false,
    version,
    createdAt: '2026-11-06T00:00:00Z',
    updatedAt: '2026-11-06T00:00:00Z',
  };
}

describe('ItemTemplateFormComponent', () => {
  let catalog: jasmine.SpyObj<ItemCatalogService>;
  let fixture: ComponentFixture<ItemTemplateFormComponent>;
  let form: ItemTemplateFormComponent;

  beforeEach(() => {
    catalog = jasmine.createSpyObj<ItemCatalogService>('ItemCatalogService', [
      'getTemplate',
      'createTemplate',
      'updateTemplate',
      'uploadIcon',
      'iconUrl',
    ]);
    TestBed.configureTestingModule({
      imports: [ItemTemplateFormComponent],
      providers: [{ provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } }, { provide: ItemCatalogService, useValue: catalog }],
    });
    fixture = TestBed.createComponent(ItemTemplateFormComponent);
    form = fixture.componentInstance;
  });

  /** Opening the dialog loads the template, as the page does it. */
  async function open(publicId: string | null) {
    form.templatePublicId = publicId;
    form.visible = true;
    await fixture.whenStable();
  }

  it('fixes the code and the type of a template that exists', async () => {
    catalog.getTemplate.and.returnValue(of(aTemplate('Iron Sword', 0)));

    await open('t-1');

    expect(form.form.controls.code.disabled).toBeTrue();
    expect(form.form.controls.itemType.disabled).toBeTrue();
    expect(form.form.controls.weaponType.disabled).toBeTrue();
    expect(form.form.controls.weaponType.value).toBe(WeaponType.ONE_HANDED_MELEE);
    expect(form.form.controls.minLevel.value).toBe(6);
    expect(form.form.controls.name.value).toBe('Iron Sword');
    expect(form.form.controls.baseStats.getRawValue()).toEqual([{ stat: 'DAMAGE', value: 12 }]);
  });

  /** A new weapon is sent with its item type's weapon type, and anything else with none. */
  it('sends the minimum level, and a weapon type for a weapon alone', async () => {
    catalog.createTemplate.and.returnValue(of(aTemplate('Staff', 0)));
    await open(null);
    form.form.patchValue({ code: 'STAFF_OAK', name: 'Oak Staff', itemType: ItemType.TWO_HANDED_WEAPON, assetKey: 'X' });
    form.form.controls.minLevel.setValue(6);
    await form.save();
    expect(catalog.createTemplate.calls.mostRecent().args[0]).toEqual(
      jasmine.objectContaining({ weaponType: WeaponType.STAFF, minLevel: 6 }),
    );

    await open(null);
    form.form.patchValue({ code: 'RING_HORN', name: 'Horn Ring', itemType: ItemType.TWO_HANDED_WEAPON, assetKey: 'X' });
    form.form.controls.itemType.setValue(ItemType.RING);
    await form.save();
    expect(catalog.createTemplate.calls.mostRecent().args[0].weaponType).toBeNull();
  });

  it('refuses a level inventory would', async () => {
    await open('t-1');
    const { minLevel } = form.form.controls;

    const valid = [0, 1, 100, 101, 1.5].map((level) => {
      minLevel.setValue(level);
      return minLevel.valid;
    });

    expect(valid).toEqual([false, true, true, false, false]);
  });

  it('reloads the template and says so when someone else saved it first', async () => {
    catalog.getTemplate.and.returnValues(of(aTemplate('Iron Sword', 0)), of(aTemplate('Their Sword', 1)));
    catalog.updateTemplate.and.returnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
    const saved = spyOn(form.saved, 'emit');
    await open('t-1');

    form.form.controls.name.setValue('My Sword');
    await form.save();

    expect(catalog.updateTemplate.calls.mostRecent().args[1].version).toBe(0);
    expect(catalog.getTemplate).toHaveBeenCalledTimes(2);
    expect(form.form.controls.name.value).toBe('Their Sword');
    expect(form.notice?.severity).toBe('warn');
    expect(form.visible).toBeTrue();
    expect(saved).not.toHaveBeenCalled();
  });

  it('shows the backend detail when a new template is refused', async () => {
    catalog.createTemplate.and.returnValue(
      throwError(() => new HttpErrorResponse({ status: 409, error: { detail: 'The code is taken' } })),
    );
    await open(null);
    form.form.patchValue({ code: 'SWORD_IRON', name: 'Iron Sword', itemType: ItemType.RING, assetKey: 'Items/X' });

    await form.save();

    expect(catalog.getTemplate).not.toHaveBeenCalled();
    expect(form.notice).toEqual({ severity: 'error', text: 'The code is taken' });
  });

  it('sends nothing while the next template is still loading', async () => {
    const slow = new Subject<ItemTemplateResponse>();
    catalog.getTemplate.and.returnValues(of(aTemplate('Iron Sword', 0)), slow);
    await open('t-1');

    form.templatePublicId = 't-2';
    await form.save();

    expect(form.loaded).toBeFalse();
    expect(form.form.controls.name.value).toBe('');
    expect(catalog.updateTemplate).not.toHaveBeenCalled();
  });

  it('sends nothing after the next template fails to load', async () => {
    catalog.getTemplate.and.returnValues(
      of(aTemplate('Iron Sword', 0)),
      throwError(() => new HttpErrorResponse({ status: 500 })),
    );
    await open('t-1');

    form.templatePublicId = 't-2';
    await fixture.whenStable();
    await form.save();

    expect(form.notice).toEqual({ severity: 'error', text: 'Failed to load the template' });
    expect(catalog.updateTemplate).not.toHaveBeenCalled();
  });

  it('leaves the open editor alone when an earlier save finishes late', async () => {
    const lateSave = new Subject<ItemTemplateResponse>();
    catalog.getTemplate.and.returnValues(of(aTemplate('Iron Sword', 0)), of(aTemplate('Steel Axe', 0, 't-2')));
    catalog.updateTemplate.and.returnValue(lateSave);
    const saved = spyOn(form.saved, 'emit');
    await open('t-1');
    const pending = form.save();

    form.close();
    await open('t-2');
    lateSave.next(aTemplate('Iron Sword', 1));
    lateSave.complete();
    await pending;

    expect(saved).toHaveBeenCalled();
    expect(form.visible).toBeTrue();
    expect(form.form.controls.name.value).toBe('Steel Axe');
  });

  it('keeps the reload error when the reload after a conflict fails', async () => {
    catalog.getTemplate.and.returnValues(
      of(aTemplate('Iron Sword', 0)),
      throwError(() => new HttpErrorResponse({ status: 500 })),
    );
    catalog.updateTemplate.and.returnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
    await open('t-1');

    await form.save();

    expect(form.notice).toEqual({ severity: 'error', text: 'Failed to load the template' });
    expect(form.loaded).toBeFalse();
  });

  it('drops an upload that finishes after the dialog moved on', async () => {
    const lateUpload = new Subject<{ hash: string; contentType: string }>();
    catalog.uploadIcon.and.returnValue(lateUpload);
    await open(null);
    const file = new File([new Uint8Array([1])], 'icon.png', { type: 'image/png' });
    const pending = form.uploadIcon({ target: { files: [file], value: '' } } as unknown as Event);

    form.close();
    await open(null);
    lateUpload.next({ hash: 'abc', contentType: 'image/png' });
    lateUpload.complete();
    await pending;

    expect(form.form.controls.iconHash.value).toBeNull();
    expect(form.uploading).toBeFalse();
  });
});
