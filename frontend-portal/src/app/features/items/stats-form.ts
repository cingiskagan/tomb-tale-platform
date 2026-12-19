import { AbstractControl, FormArray, FormControl, FormGroup, ValidationErrors, ValidatorFn, Validators } from '@angular/forms';
import { BonusLineRequest, Stat, Stats } from '../../core/api';

/** One stat and its number, as the stats editor shows it: a value, or a custom line's quality. */
export type StatRow = FormGroup<{
  stat: FormControl<Stat | null>;
  value: FormControl<number | null>;
}>;

/** What inventory takes as a base stat or a set's bonus: a whole number from 0 to 10000. */
const STAT_VALUE = [Validators.pattern(/^\d+$/), Validators.max(10_000)];

export function statRow(
  stat: Stat | null = null,
  value: number | null = null,
  limits: ValidatorFn[] = STAT_VALUE,
): StatRow {
  return new FormGroup({
    stat: new FormControl<Stat | null>(stat, Validators.required),
    value: new FormControl<number | null>(value, [Validators.required, ...limits]),
  });
}

/** The rows for stats the backend sent, in the order it sent them. */
export function statRows(stats: Stats): StatRow[] {
  return (Object.entries(stats) as [Stat, number][]).map(([stat, value]) => statRow(stat, value));
}

/** The rows as the backend takes them. */
export function statsOf(rows: FormArray<StatRow>): Stats {
  const stats: Stats = {};
  for (const row of rows.controls) {
    const { stat, value } = row.getRawValue();
    if (stat !== null && value !== null) {
      stats[stat] = value;
    }
  }
  return stats;
}

/** The rows as bonus lines, in their order, each number a quality. Unlike stats, a stat may repeat. */
export function linesOf(rows: FormArray<StatRow>): BonusLineRequest[] {
  return rows.controls
    .map((row) => row.getRawValue())
    .flatMap(({ stat, value }) => (stat !== null && value !== null ? [{ stat, quality: value }] : []));
}

/** A stat may appear once, or the second row would silently replace the first. */
export function uniqueStats(control: AbstractControl): ValidationErrors | null {
  const stats = (control as FormArray<StatRow>).controls
    .map((row) => row.controls.stat.value)
    .filter((stat) => stat !== null);
  return new Set(stats).size === stats.length ? null : { duplicateStat: true };
}

export function statArray(stats: Stats = {}): FormArray<StatRow> {
  return new FormArray<StatRow>(statRows(stats), uniqueStats);
}
