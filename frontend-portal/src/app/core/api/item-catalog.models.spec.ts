import { lineValue } from './item-catalog.models';

describe('lineValue', () => {
  it('runs from the rounded low end to the rounded high end, and past it above quality 1', () => {
    const damageAtLevelSix = { min: 2.1, max: 6.3 };

    expect([0, 0.5, 1, 2].map((quality) => lineValue(damageAtLevelSix, quality))).toEqual([2, 4, 6, 11]);
  });

  /** 1.3 + 2 × 2.6 is 6.5, which floating point makes 6.499999999999999. */
  it('rounds a half up, as inventory does', () => {
    expect(lineValue({ min: 1.3, max: 3.9 }, 2)).toBe(7);
  });

  it('is at least 1', () => {
    expect(lineValue({ min: 0.1, max: 0.3 }, 0)).toBe(1);
  });
});
