import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { Subject, of, throwError } from 'rxjs';
import {
  BonusRanges,
  DealerService,
  ItemCatalogService,
  ItemTemplateResponse,
  ItemType,
  Rarity,
  StandEntry,
} from '../../core/api';
import { CustomEntryFormComponent } from './custom-entry-form.component';

const RING = {
  publicId: 't-ring',
  code: 'RING_GOLD',
  name: 'Gold Ring',
  itemType: ItemType.RING,
  minLevel: 6,
} as ItemTemplateResponse;
/** Level 6: 10% and 30% of 21. */
const RANGES: BonusRanges = { RING: { DAMAGE: { min: 2.1, max: 6.3 } } };

describe('CustomEntryFormComponent', () => {
  let dealerService: jasmine.SpyObj<DealerService>;
  let itemCatalogService: jasmine.SpyObj<ItemCatalogService>;
  let fixture: ComponentFixture<CustomEntryFormComponent>;
  let form: CustomEntryFormComponent;

  beforeEach(() => {
    dealerService = jasmine.createSpyObj<DealerService>('DealerService', ['addEntry']);
    itemCatalogService = jasmine.createSpyObj<ItemCatalogService>('ItemCatalogService', ['getBonusRanges']);
    itemCatalogService.getBonusRanges.and.returnValue(of(RANGES));
    TestBed.configureTestingModule({
      imports: [CustomEntryFormComponent],
      providers: [
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
        { provide: DealerService, useValue: dealerService },
        { provide: ItemCatalogService, useValue: itemCatalogService },
      ],
    });
    fixture = TestBed.createComponent(CustomEntryFormComponent);
    form = fixture.componentInstance;
    form.dealerCode = 'TOWN_JEWELER';
    form.template = RING;
    form.visible = true;
  });

  it('adds the template with the rarity and the exact bonus, a stat twice too, then closes', async () => {
    dealerService.addEntry.and.returnValue(of({ publicId: 'e-1' } as StandEntry));
    const saved = spyOn(form.saved, 'emit');
    form.form.controls.rarity.setValue(Rarity.PURPLE);
    form.form.controls.bonus.setValue([
      { stat: 'DAMAGE', value: 1.5 },
      { stat: 'CRIT_CHANCE', value: 0 },
      { stat: 'DAMAGE', value: 1.5 },
    ]);

    expect(form.form.valid).toBeTrue();
    await form.save();

    expect(dealerService.addEntry).toHaveBeenCalledWith('TOWN_JEWELER', {
      templateId: 't-ring',
      rarity: Rarity.PURPLE,
      bonus: [
        { stat: 'DAMAGE', quality: 1.5 },
        { stat: 'CRIT_CHANCE', quality: 0 },
        { stat: 'DAMAGE', quality: 1.5 },
      ],
    });
    expect(saved).toHaveBeenCalled();
    expect(form.visible).toBeFalse();
  });

  it("stays open with inventory's reason when it refuses", async () => {
    dealerService.addEntry.and.returnValue(
      throwError(() => new HttpErrorResponse({ status: 403, error: { detail: 'Custom stand items are off' } })),
    );
    form.form.controls.rarity.setValue(Rarity.GRAY);

    await form.save();

    expect(form.error).toBe('Custom stand items are off');
    expect(form.visible).toBeTrue();
  });

  /** Pressing Save, or Enter in a stat field, twice adds the entry once. */
  it('sends one entry when saved twice before the first answers', async () => {
    const answer = new Subject<StandEntry>();
    dealerService.addEntry.and.returnValue(answer);
    form.form.controls.rarity.setValue(Rarity.GRAY);

    const first = form.save();
    await form.save();
    answer.next({ publicId: 'e-1' } as StandEntry);
    answer.complete();
    await first;

    expect(dealerService.addEntry).toHaveBeenCalledTimes(1);
  });

  it('opens blank each time, with the five empty rows of a red item', async () => {
    form.form.controls.rarity.setValue(Rarity.GREEN);
    form.form.controls.bonus.setValue([{ stat: 'DAMAGE', value: 1.5 }]);

    form.close();
    form.visible = true;

    expect(form.form.controls.rarity.value).toBe(Rarity.RED);
    expect(form.form.controls.bonus.getRawValue()).toEqual(Array(5).fill({ stat: null, value: null }));
  });

  /** Inventory refuses a bonus with more or fewer lines than the rarity rolls, so the admin can't add or remove one. */
  it('gives the bonus as many rows as the rarity rolls, keeping the filled ones', async () => {
    form.form.controls.rarity.setValue(Rarity.BLUE);
    form.form.controls.bonus.at(0).setValue({ stat: 'DAMAGE', value: 1.5 });
    expect(form.form.controls.bonus.length).toBe(2);

    form.form.controls.rarity.setValue(Rarity.ORANGE);
    expect(form.form.controls.bonus.length).toBe(4);
    expect(form.form.controls.bonus.at(0).getRawValue()).toEqual({ stat: 'DAMAGE', value: 1.5 });

    form.form.controls.rarity.setValue(Rarity.GRAY);
    expect(form.form.controls.bonus.length).toBe(0);

    form.form.controls.rarity.setValue(Rarity.GREEN);
    fixture.detectChanges();
    await fixture.whenStable();
    expect(document.querySelectorAll('.stat-row').length).toBe(1);
    expect(document.querySelector('[aria-label="Remove stat"]')).toBeNull();
    expect(Array.from(document.querySelectorAll('button')).some((b) => b.textContent?.includes('Add stat'))).toBeFalse();
  });

  it('warns when gray is picked for a ring', async () => {
    form.form.controls.rarity.setValue(Rarity.GRAY);
    fixture.detectChanges();
    await fixture.whenStable();
    expect(document.querySelector('.gray-warning')).not.toBeNull();

    form.form.controls.rarity.setValue(Rarity.GREEN);
    fixture.detectChanges();
    expect(document.querySelector('.gray-warning')).toBeNull();
  });

  /** The line example in docs/design/items.md: 0, 0.5 and 1 give 2, 4 and 6. 1.5 is allowed, though no roll gives it. */
  it("shows a stat's range at the template's level and the value each quality gives", async () => {
    form.form.controls.rarity.setValue(Rarity.GREEN);
    const row = form.form.controls.bonus.at(0);
    row.setValue({ stat: 'DAMAGE', value: -0.1 });
    expect(form.form.valid).toBeFalse();

    // The ranges load when the dialog opens.
    await fixture.whenStable();
    expect(itemCatalogService.getBonusRanges).toHaveBeenCalledOnceWith(6);
    for (const [quality, value] of [[0, 2], [0.5, 4], [1, 6], [1.5, 8]]) {
      row.controls.value.setValue(quality);
      fixture.detectChanges();
      expect(form.form.valid).toBeTrue();
      expect(hints()).toEqual(['Rolls 2–6', `Adds ${value}`]);
    }

    row.controls.stat.setValue('MAX_HP');
    fixture.detectChanges();
    expect(hints()).toEqual(['Never rolls on this item']);
  });

  /** Inventory refuses the same ones, but only after a save. */
  it('takes a quality with at most four digits and four decimals, and says so', async () => {
    form.form.controls.rarity.setValue(Rarity.GREEN);
    const row = form.form.controls.bonus.at(0);
    row.controls.stat.setValue('DAMAGE');

    const valid = [0, 1.5, 9999.9999, 10000, 0.12345, -0.1].map((quality) => {
      row.controls.value.setValue(quality);
      return form.form.valid;
    });
    expect(valid).toEqual([true, true, true, false, false, false]);

    row.controls.value.markAsTouched();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(document.querySelector('mat-error')?.textContent).toContain('at most 4 decimals');
  });

  /** Reopened for a template of another level, the dialog drops the first level's late answer. */
  it("keeps the new template's ranges when the old one's arrive after them", async () => {
    const levelSix = new Subject<BonusRanges>();
    const levelOne: BonusRanges = { RING: { DAMAGE: { min: 0.8, max: 2.4 } } };
    itemCatalogService.getBonusRanges.and.callFake((level) => (level === 6 ? levelSix : of(levelOne)));
    form.close();
    form.visible = true;

    form.close();
    form.template = { ...RING, minLevel: 1 };
    form.visible = true;
    await new Promise((resolve) => setTimeout(resolve));
    levelSix.next(RANGES);
    await new Promise((resolve) => setTimeout(resolve));

    expect(form.ranges).toEqual(levelOne.RING!);
  });

  function hints(): (string | undefined)[] {
    return Array.from(document.querySelectorAll('mat-hint')).map((hint) => hint.textContent?.trim());
  }
});
