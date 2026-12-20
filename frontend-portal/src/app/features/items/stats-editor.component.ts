import { Component, Input, ChangeDetectionStrategy } from '@angular/core';
import { FormArray, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { BonusRange, STATS, Stat, lineValue } from '../../core/api';
import { StatRow, statRow } from './stats-form';

/** Edits stat names and numbers: a template's base stats, a set's bonus, or a custom item's line qualities. */
@Component({
  selector: 'app-stats-editor',
  standalone: true,
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, MatSelectModule],
  templateUrl: './stats-editor.component.html',
  changeDetection: ChangeDetectionStrategy.Eager,
  styleUrl: './items.css',
})
export class StatsEditorComponent {
  @Input({ required: true }) rows!: FormArray<StatRow>;
  @Input() label = 'Stats';
  /** Hides Add and Remove, for rows whose number the owner decides. */
  @Input() fixedRows = false;
  /** The numbers are line qualities, so each shows the value it gives in `ranges`. */
  @Input() qualities = false;
  /** What each stat rolls, shown under a picked stat, or null for no hint. */
  @Input() ranges: Partial<Record<Stat, BonusRange>> | null = null;

  readonly statOptions = STATS.map((stat) => ({ label: stat, value: stat }));

  add() {
    this.rows.push(statRow());
  }

  remove(index: number) {
    this.rows.removeAt(index);
  }

  rangeHint(stat: Stat): string {
    const range = this.ranges?.[stat];
    return range ? `Rolls ${lineValue(range, 0)}–${lineValue(range, 1)}` : 'Never rolls on this item';
  }

  /** What the row's quality gives, or null while the row or the ranges can't tell. */
  valueHint(row: StatRow): string | null {
    const { stat, value } = row.getRawValue();
    const range = stat && this.ranges?.[stat];
    return this.qualities && range && value !== null && row.valid ? `Adds ${lineValue(range, value)}` : null;
  }
}
