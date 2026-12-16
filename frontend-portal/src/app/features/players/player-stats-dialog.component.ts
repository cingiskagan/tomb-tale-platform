import { Component, EventEmitter, Input, Output, inject, ChangeDetectionStrategy } from '@angular/core';
import { AbstractControl, ReactiveFormsModule, FormBuilder, ValidationErrors, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { PlayerService, Player, ProgressEntry, ProgressKind } from '../../core/api';
import { DialogDirective, NotificationService } from '../../core/ui';
import { problemDetail } from '../items/problem-detail';
import { firstValueFrom } from 'rxjs';

/** What the platform accepts as a progress code: the game data's names. */
export const CODE_PATTERN = /^[A-Z][A-Z0-9_]{0,63}$/;

type RowGroup = ReturnType<PlayerStatsDialogComponent['rowGroup']>;

/**
 * Edits the progress rows of a player's first character: XP and level per weapon type, skill and passive, and a
 * new row by kind and code. A save sends only the changed and added rows, so it leaves a report's gains alone.
 */
@Component({
    selector: 'app-player-stats-dialog',
    standalone: true,
    imports: [
        ReactiveFormsModule,
        MatButtonModule,
        MatDialogModule,
        MatFormFieldModule,
        MatInputModule,
        MatProgressSpinnerModule,
        MatSelectModule,
        DialogDirective,
    ],
    changeDetection: ChangeDetectionStrategy.Eager,
    templateUrl: './player-stats-dialog.component.html',
    styleUrl: './player-stats-dialog.component.css'
})
export class PlayerStatsDialogComponent {
    @Input() set visible(value: boolean) {
        this._visible = value;
        if (value) void this.open();
    }
    get visible() { return this._visible; }
    @Input() set player(val: Player | null) {
        this._player = val;
        if (this._visible) void this.open();
    }
    get player() { return this._player; }
    private _visible = false;
    private _player: Player | null = null;

    @Output() visibleChange = new EventEmitter<boolean>();
    @Output() saved = new EventEmitter<void>();

    private readonly fb = inject(FormBuilder);
    private readonly playerService = inject(PlayerService);
    private readonly notifications = inject(NotificationService);

    readonly kinds = Object.values(ProgressKind);
    readonly rows = this.fb.array<RowGroup>([]);
    readonly form = this.fb.group({ rows: this.rows });
    readonly addForm = this.fb.nonNullable.group(
        {
            kind: [ProgressKind.SKILL],
            code: ['', [Validators.required, Validators.pattern(CODE_PATTERN)]]
        },
        { validators: (group: AbstractControl) => this.duplicate(group) }
    );
    saving = false;
    /** True while the characters are being read. */
    loading = false;
    /** The character the rows belong to, or null while none is loaded. */
    private characterPublicId: string | null = null;
    /** The rows as read, to tell which ones the admin changed. */
    private readRows: ProgressEntry[] = [];
    /** Moves when the dialog opens or closes, so a late answer from an earlier opening is dropped. */
    private session = 0;

    /** The player's name, then their character's. */
    get playerLabel(): string {
        const character = this._player?.characters?.[0];
        return (this._player?.displayName || 'Loading...') + (character ? ` (${character.name})` : '');
    }

    /** The highest weapon type level, or 1, as the platform derives it. */
    get characterLevel(): number {
        const levels = this.rows.getRawValue()
            .filter((row) => row.kind === ProgressKind.WEAPON_TYPE)
            .map((row) => row.level ?? 1);
        return Math.max(1, ...levels);
    }

    get canSave(): boolean {
        return !!this.characterPublicId && this.changedRows().length > 0 && this.form.valid && !this.saving
            && !this.loading;
    }

    /** True once the character is read, so a new row is checked against the stored ones. */
    get canAdd(): boolean {
        return !!this.characterPublicId && this.addForm.valid;
    }

    close() {
        this.session++;
        this.saving = false;
        this.loading = false;
        this._visible = false;
        this.visibleChange.emit(false);
    }

    /** Upper-cases the typed code, because codes are upper case. */
    upcase() {
        const code = this.addForm.controls.code;
        const upper = code.value.toUpperCase();
        if (upper !== code.value) code.setValue(upper);
    }

    addRow() {
        if (!this.canAdd) return;
        const { kind, code } = this.addForm.getRawValue();
        this.rows.push(this.rowGroup({ kind, code, experiencePoints: 0, level: 1 }));
        this.addForm.controls.code.reset('');
    }

    async save() {
        if (!this.canSave) return;
        const session = this.session;
        const characterPublicId = this.characterPublicId as string;
        this.saving = true;

        try {
            await firstValueFrom(this.playerService.updateCharacterStats(
                this._player!.publicId,
                characterPublicId,
                { progress: this.changedRows() }
            ));
            // The page still reloads the saved player, but an earlier opening's save leaves the open one alone.
            this.saved.emit();
            if (session === this.session) this.close();
        } catch (err) {
            if (session !== this.session) return;
            console.error('Failed to update stats:', err);
            this.notifications.error(problemDetail(err, 'Update failed'));
        } finally {
            if (session === this.session) this.saving = false;
        }
    }

    protected rowGroup(entry: ProgressEntry) {
        return this.fb.nonNullable.group({
            kind: [entry.kind],
            code: [entry.code],
            experiencePoints: [entry.experiencePoints, [Validators.required, Validators.min(0)]],
            level: [entry.level, [Validators.required, Validators.min(1)]]
        });
    }

    /** The added rows, and those whose XP or level differs from the one read. */
    private changedRows(): ProgressEntry[] {
        return (this.rows.getRawValue() as ProgressEntry[]).filter((row) => {
            const read = this.readRows.find((entry) => entry.kind === row.kind && entry.code === row.code);
            return !read || read.experiencePoints !== row.experiencePoints || read.level !== row.level;
        });
    }

    private duplicate(group: AbstractControl): ValidationErrors | null {
        const { kind, code } = group.value as { kind: ProgressKind; code: string };
        return this.rows.value.some((row) => row.kind === kind && row.code === code) ? { duplicate: true } : null;
    }

    private async open() {
        const session = ++this.session;
        this.saving = false;
        this.rows.clear();
        this.characterPublicId = null;
        this.readRows = [];
        this.addForm.reset({ kind: ProgressKind.SKILL, code: '' });
        const player = this._player;
        const character = player?.characters?.[0];
        if (!player || !character) return;
        this.loading = true;
        try {
            const characters = await firstValueFrom(this.playerService.listCharacters(player.publicId));
            if (session !== this.session) return;
            const detail = characters.find((c) => c.publicId === character.publicId);
            this.characterPublicId = detail?.publicId ?? null;
            this.readRows = detail?.progress ?? [];
            this.readRows.forEach((entry) => this.rows.push(this.rowGroup(entry)));
            // A code typed during the load was checked against no rows.
            this.addForm.updateValueAndValidity();
        } catch (err) {
            if (session !== this.session) return;
            console.error('Failed to load characters:', err);
            this.notifications.error(problemDetail(err, 'Failed to load the character'));
        } finally {
            if (session === this.session) this.loading = false;
        }
    }
}
