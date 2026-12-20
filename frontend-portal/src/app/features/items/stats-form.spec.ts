import { statArray, statRow, statsOf } from './stats-form';

describe('stats form', () => {
  it('turns stats into rows and back', () => {
    const rows = statArray({ DAMAGE: 12, CRIT_CHANCE: 3 });

    expect(rows.length).toBe(2);
    expect(statsOf(rows)).toEqual({ DAMAGE: 12, CRIT_CHANCE: 3 });
  });

  it('leaves out a row that is not filled in yet', () => {
    const rows = statArray({ ARMOR: 5 });
    rows.push(statRow());

    expect(statsOf(rows)).toEqual({ ARMOR: 5 });
    expect(rows.invalid).toBeTrue();
  });

  it('takes a whole number from 0 to 10000, as inventory does', () => {
    const valid = [-1, 0, 1.5, 10000, 10001].map((value) => statArray({ ARMOR: value }).valid);

    expect(valid).toEqual([false, true, false, true, false]);
  });

  it('refuses the same stat twice', () => {
    const rows = statArray({ ARMOR: 5 });
    rows.push(statRow('ARMOR', 7));

    expect(rows.hasError('duplicateStat')).toBeTrue();
  });
});
