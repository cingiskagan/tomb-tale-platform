import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { of, Subject, throwError } from 'rxjs';
import {
  DealerService,
  InventoryService,
  ItemCatalogService,
  ItemTemplateResponse,
  ItemType,
  Rarity,
  Stand,
  StandEntry,
  WeaponType,
} from '../../core/api';
import { NotificationService } from '../../core/ui';
import { StandEditorComponent } from './stand-editor.component';

function aTemplate(code: string, retired = false): ItemTemplateResponse {
  return {
    publicId: `id-${code}`,
    code,
    name: code,
    itemType: ItemType.ONE_HANDED_WEAPON,
    weaponType: WeaponType.ONE_HANDED_MELEE,
    minLevel: 1,
    maxStackSize: 1,
    price: 150,
    baseStats: {},
    assetKey: `Items/${code}`,
    iconHash: null,
    itemSetId: null,
    retired,
    version: 0,
    createdAt: '',
    updatedAt: '',
  };
}

function anEntry(publicId: string, rarity: Rarity, price: number, bonus: StandEntry['bonus'] = null): StandEntry {
  return {
    publicId,
    code: 'SWORD_IRON',
    name: 'Iron Sword',
    itemType: ItemType.ONE_HANDED_WEAPON,
    setCode: null,
    weaponType: null,
    minLevel: 1,
    iconUrl: null,
    baseStats: {},
    rarity,
    bonus,
    price,
  };
}

const BLACKSMITH = {
  publicId: 'd-1',
  code: 'TOWN_BLACKSMITH',
  name: 'Blacksmith',
  retired: false,
  version: 0,
  createdAt: '',
  updatedAt: '',
};

function standOf(entries: StandEntry[]): Stand {
  return { code: BLACKSMITH.code, name: BLACKSMITH.name, entries, sets: [] };
}

describe('StandEditorComponent', () => {
  let dealerService: jasmine.SpyObj<DealerService>;
  let catalog: jasmine.SpyObj<ItemCatalogService>;
  let notifications: jasmine.SpyObj<NotificationService>;
  let fixture: ComponentFixture<StandEditorComponent>;
  let editor: StandEditorComponent;

  beforeEach(() => {
    dealerService = jasmine.createSpyObj<DealerService>('DealerService', ['getStand', 'addEntry', 'removeEntry']);
    catalog = jasmine.createSpyObj<ItemCatalogService>('ItemCatalogService', [
      'listTemplates',
      'iconUrl',
      'getBonusRanges',
    ]);
    catalog.getBonusRanges.and.returnValue(of({}));
    catalog.listTemplates.and.returnValue(
      of({
        content: [aTemplate('SWORD_IRON'), aTemplate('AXE_OLD', true)],
        page: { number: 0, size: 10, totalElements: 2, totalPages: 1 },
      }),
    );
    notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['error', 'success']);
    TestBed.configureTestingModule({
      imports: [StandEditorComponent],
      providers: [
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
        { provide: DealerService, useValue: dealerService },
        { provide: ItemCatalogService, useValue: catalog },
        { provide: InventoryService, useValue: jasmine.createSpyObj<InventoryService>('InventoryService', ['iconUrl']) },
        { provide: NotificationService, useValue: notifications },
      ],
    });
    fixture = TestBed.createComponent(StandEditorComponent);
    editor = fixture.componentInstance;
  });

  async function open(entries: StandEntry[], customEnabled = false) {
    dealerService.getStand.and.returnValue(of(standOf(entries)));
    editor.customEnabled = customEnabled;
    editor.dealer = BLACKSMITH;
    editor.visible = true;
    await settle();
  }

  async function settle() {
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  function find(selector: string): HTMLElement | null {
    return document.querySelector(selector);
  }

  /** Drags the template's catalog row onto the stand, as a browser does it. */
  async function dragOntoStand(code: string) {
    const dataTransfer = new DataTransfer();
    find(`[data-template="${code}"]`)!.dispatchEvent(new DragEvent('dragstart', { dataTransfer, bubbles: true }));
    find('section.stand')!.dispatchEvent(new DragEvent('drop', { dataTransfer, bubbles: true, cancelable: true }));
    await fixture.whenStable();
    fixture.detectChanges();
  }

  afterEach(() => fixture.destroy());

  it("loads the stand by its dealer's code and shows each entry's price", async () => {
    await open([anEntry('e-1', Rarity.BLUE, 1350)]);

    expect(dealerService.getStand).toHaveBeenCalledWith('TOWN_BLACKSMITH');
    expect(find('[data-entry="e-1"]')?.textContent).toContain('1350');
  });

  it('adds a template dropped on the stand at the picked rarity, and reloads the stand', async () => {
    await open([]);
    editor.rarity.setValue(Rarity.PURPLE);
    dealerService.addEntry.and.returnValue(of(anEntry('e-2', Rarity.PURPLE, 4050)));
    dealerService.getStand.and.returnValue(of(standOf([anEntry('e-2', Rarity.PURPLE, 4050)])));

    await dragOntoStand('SWORD_IRON');

    expect(dealerService.addEntry).toHaveBeenCalledWith('TOWN_BLACKSMITH', {
      templateId: 'id-SWORD_IRON',
      rarity: Rarity.PURPLE,
    });
    expect(find('[data-entry="e-2"]')).not.toBeNull();
  });

  /** The stand already sells an axe. A sword is added before the first read answers. */
  it('shows the whole stand when an entry is added while the first read is still on its way', async () => {
    const axe = anEntry('e-axe', Rarity.GRAY, 150);
    const sword = anEntry('e-sword', Rarity.GRAY, 150);
    const firstRead = new Subject<Stand>();
    dealerService.getStand.and.returnValues(firstRead, of(standOf([axe, sword])));
    editor.dealer = BLACKSMITH;
    editor.visible = true;
    await settle();
    dealerService.addEntry.and.returnValue(of(sword));

    await dragOntoStand('SWORD_IRON');
    expect(dealerService.getStand).toHaveBeenCalledTimes(2);
    firstRead.next(standOf([axe]));
    firstRead.complete();
    await settle();

    expect(find('[data-entry="e-axe"]')).not.toBeNull();
    expect(find('[data-entry="e-sword"]')).not.toBeNull();
  });

  it('warns about amulets and rings only while the drop rarity is gray', async () => {
    await open([]);
    expect(find('.gray-warning')).not.toBeNull();

    editor.rarity.setValue(Rarity.GREEN);
    await settle();

    expect(find('.gray-warning')).toBeNull();
  });

  it('never adds a retired template', async () => {
    await open([]);

    await dragOntoStand('AXE_OLD');

    expect(dealerService.addEntry).not.toHaveBeenCalled();
  });

  it("shows inventory's reason when it refuses an entry", async () => {
    await open([]);
    dealerService.addEntry.and.returnValue(
      throwError(() => new HttpErrorResponse({ status: 409, error: { detail: 'The item template SWORD_IRON is retired' } })),
    );

    await dragOntoStand('SWORD_IRON');

    expect(notifications.error).toHaveBeenCalledWith('The item template SWORD_IRON is retired');
    expect(editor.busy).toBeFalse();
  });

  it('takes no other change until the reload after a change ends', async () => {
    await open([anEntry('e-1', Rarity.GRAY, 150), anEntry('e-2', Rarity.GRAY, 150)]);
    dealerService.removeEntry.and.returnValue(of(undefined));
    const reload = new Subject<Stand>();
    dealerService.getStand.and.returnValue(reload);

    find('[data-entry="e-1"] button')!.click();
    await settle();
    find('[data-entry="e-2"] button')!.click();
    await dragOntoStand('SWORD_IRON');

    expect(dealerService.removeEntry).toHaveBeenCalledTimes(1);
    expect(dealerService.addEntry).not.toHaveBeenCalled();
    expect(find('section.stand')?.classList).toContain('busy');
    reload.next(standOf([anEntry('e-2', Rarity.GRAY, 150)]));
    reload.complete();
    await settle();
    expect(editor.busy).toBeFalse();
  });

  it('takes an entry off the stand', async () => {
    await open([anEntry('e-1', Rarity.GRAY, 150)]);
    dealerService.removeEntry.and.returnValue(of(undefined));
    dealerService.getStand.and.returnValue(of(standOf([])));

    find('[data-entry="e-1"] button')!.click();
    await settle();

    expect(dealerService.removeEntry).toHaveBeenCalledWith('TOWN_BLACKSMITH', 'e-1');
    expect(find('[data-entry="e-1"]')).toBeNull();
  });

  /** A catalog page that answers after the editor closed changes nothing and reports nothing. */
  it('drops a catalog answer that arrives after the editor closed', async () => {
    const lateCatalog = new Subject<never>();
    catalog.listTemplates.and.returnValue(lateCatalog);
    await open([]);

    editor.close();
    lateCatalog.error(new HttpErrorResponse({ status: 500 }));
    await settle();

    expect(notifications.error).not.toHaveBeenCalled();
  });

  it('offers custom items only while inventory takes them', async () => {
    await open([anEntry('e-1', Rarity.RED, 36450, [{ stat: 'DAMAGE', quality: 24.5, value: 40 }])]);
    expect(find('[aria-label="Custom item"]')).toBeNull();
    expect(find('[data-entry="e-1"]')?.textContent).toContain('Custom: DAMAGE 40');
    fixture.destroy();

    fixture = TestBed.createComponent(StandEditorComponent);
    editor = fixture.componentInstance;
    await open([], true);
    expect(find('[data-template="SWORD_IRON"] [aria-label="Custom item"]')).not.toBeNull();
  });

  /** The form reads the ranges as it opens, so it must have the clicked template by then, on the first click too. */
  it("opens the custom item form with the ranges of the clicked template's level", async () => {
    catalog.listTemplates.and.returnValue(
      of({
        content: [{ ...aTemplate('KNIFE_BRONZE'), minLevel: 6 }],
        page: { number: 0, size: 10, totalElements: 1, totalPages: 1 },
      }),
    );
    await open([], true);

    find('[data-template="KNIFE_BRONZE"] [aria-label="Custom item"]')!.click();
    await settle();

    expect(catalog.getBonusRanges).toHaveBeenCalledOnceWith(6);
  });
});
