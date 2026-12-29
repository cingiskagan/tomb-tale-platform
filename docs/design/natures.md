# Natures

**Not built yet, and not to be built before the MVP is out.** The MVP's code only has to leave room for this.

A nature is a passive system that brings damage types. A player uses one at a time. It turns part of the raw damage into its own type and makes that part a little stronger. It gains XP as monsters die, by the same rule and from the same table as [passives](levels.md), and has levels 1 to 10. Each nature has a role and two signature effects: a personal one for the user, and a group one. Monsters can have natures too.

## The four natures

| Nature | Role | Personal effect | Group effect | Opposite |
| --- | --- | --- | --- | --- |
| Fire | Damage | Burn: part of the hit's damage is dealt again over time | Burning enemies take more damage from everyone | Ice |
| Ice | Control | Brittle: a higher crit chance against slowed enemies | Slow: enemies that are hit are slowed | Fire |
| Divine | Group protection | Holy Might, which [will change](#open): after a hit, the user's healing is stronger for a few seconds | Absorb Shield, for the user and nearby allies | Dread |
| Dread | Survival | Life Steal: part of the hit's damage returns to the user as HP | Attack Reduction: enemies that are hit deal less damage | Divine |

- Each nature is useful both alone and in a group.
- Divine's personal effect works best with Heal, which makes Divine the group's healer.
- Absorb Shield is an effect, not the shield a character wears.

## Conversion

- Conversion rate = nature rate × the weapon's nature affinity.
- **Nature rate:** 10% at level 1, +10% per level, 100% at level 10.
- **Nature affinity:** one-handed melee 0.5, staff 1.0. A new weapon gets its own, for example 0.5 for a bow.
- **Amplification** makes the converted part stronger: 2% at level 1, +2% per level, 20% at level 10. No extra damage is added apart from it.

| Nature level | Nature rate | One-handed melee converts | Staff converts | Amplification |
| --- | --- | --- | --- | --- |
| 1 | 10% | 5% | 10% | 2% |
| 5 | 50% | 25% | 50% | 10% |
| 10 | 100% | 50% | 100% | 20% |

## How strong an effect is

```text
Effect strength = base strength × (1 − w + w × nature affinity)
w = how much the effect depends on affinity, from 0 to 1, default 0
```

- With w = 0, every weapon gets the full effect. This is the current decision.
- With w = 1, a one-handed melee weapon gets half. With w = 0.5 it gets 75%, and a staff always 100%.
- It changes an effect's size, a percentage or an amount, and never its duration.
- It is data, and can differ per nature or per effect.
- Effects based on damage (Burn, Life Steal) use the hit's damage before conversion.

Values at level 5:

| Effect | Value | Duration |
| --- | --- | --- |
| Burn | 30% of the hit's damage | 3 s |
| More damage on burning enemies | 10% (6% at level 1, +1% per level, 15% at level 10) | while burning |
| Brittle | +10% crit chance | |
| Slow | 25% | 2 s |
| Holy Might | +20% healing | 3 s |
| Absorb Shield | 5% of the user's max HP | 3 s |
| Life Steal | 5% of the hit's damage | |
| Attack Reduction | 10% | 4 s |

The levels of "more damage on burning enemies" are decided. The other values are examples.

## Weakness and resistance

- **Only monsters have weaknesses:** a monster takes 25% more damage from its opposite nature.
- **Everyone, player or monster, takes 25% less damage from their own nature.** This comes only from having the nature: no item or stat raises it.
- A monster with a nature attacks entirely with that nature. A monster without one is neutral.
- **Against a monster of the same nature, a nature gives nothing.** The converted part isn't amplified, no effect works, and the 25% resistance still applies to it.
- Weakness and resistance touch only the converted part.

## When an effect triggers

| Effect | Kind | Trigger | Goes to | Per skill use |
| --- | --- | --- | --- | --- |
| Fire: Burn | Personal | every hit | the enemy | once per enemy hit |
| Fire: more damage | Group | with Burn | the enemy | once per enemy hit |
| Ice: Slow | Group | every hit | the enemy | once per enemy hit |
| Ice: Brittle | Personal | every hit on a slowed enemy | the user's hit | every hit |
| Divine: Absorb Shield | Group | the skill's first hit | the user and nearby allies | once |
| Divine: Holy Might | Personal | the skill's first hit | the user | once |
| Dread: Attack Reduction | Group | every hit | the enemy | once per enemy hit |
| Dread: Life Steal | Personal | every hit | the user | in proportion to the damage |

- An area skill gains nothing unfair. Each enemy carries its own effect, Life Steal follows the damage, and the fixed effects for players come once per skill use.
- A Divine player has no Absorb Shield before their first hit. That is on purpose: they must attack to protect the group.
- A Divine player who attacks often keeps the shield up almost all the time, so tune its size with care.

## Rules

- **Effects don't stack.** A target carries one of each type, with the values of the player who applied it.
- **A stronger effect replaces a weaker one, and a weaker one is ignored.** Strength is the nature's level, and an equal level refreshes the effect. This holds for Burn, Slow, Attack Reduction, Absorb Shield and Holy Might. One mechanism runs all five.
- **They work at full strength on bosses too.**
- Items have no line for one nature. A "nature power" line strengthens whichever is active. Life Steal comes only from Dread, and Slow only from Ice.
- There is no separate multiplier for spell damage. If needed, natures get stronger on staff skills.
- Each skill has one visual effect. Its colour and impact particle change with the nature.

## Order of calculation (suggested)

**Player to monster:**

1. The hit's damage by the [damage formula](combat.md#damage), crits included. For an Ice player and a slowed target, Brittle adds to crit chance. Effects based on damage use this value.
2. The conversion rate's share becomes nature damage, and the rest stays raw.
3. Nature part × (1 + amplification), but not against the same nature.
4. Nature part × 1.25 against the opposite nature, or × 0.75 against the same.
5. If the target is burning: (raw + nature) × (1 + the increase). The hit that starts the Burn doesn't gain from it.
6. The result comes off the monster's HP.

**Monster to player:**

1. The monster's damage, × (1 − reduction) under Attack Reduction.
2. × 0.75 if the player has the monster's nature.
3. The armor's damage reduction.
4. An Absorb Shield takes its share first.
5. The rest comes off HP.

## Examples

A 100-damage hit with level 5 Fire, without the increase from burning:

| Target | One-handed melee (25% converted) | Staff (50% converted) |
| --- | --- | --- |
| No nature | 75 + 27.5 = 102.5 | 50 + 55 = 105 |
| Ice (weak to Fire) | 75 + 27.5 × 1.25 = 109.375 | 50 + 55 × 1.25 = 118.75 |
| Fire (same nature) | 75 + 25 × 0.75 = 93.75 | 50 + 50 × 0.75 = 87.5 |

The others, at level 5:

- **Burn, w = 0:** a 100-damage hit burns for 30 with either weapon. **With w = 0.5:** 100 × 0.30 × 0.75 = 22.5 with one-handed melee, 30 with the staff.
- **More damage:** a one-handed player's 40-damage hit deals 44 to a burning enemy.
- **Replacing:** a level 7 Fire player sets an enemy on fire (+12%). A level 4 player's hit changes nothing. A level 9 player's hit refreshes it with their own values (+14%).
- **Brittle:** 7% crit chance becomes 17% on a slowed enemy.
- **Holy Might:** Heal's 57.5 per target becomes 57.5 × 1.2 = 69.
- **Life Steal:** a 100-damage hit gives the user 5 HP.
- **Attack Reduction:** a monster that hits for 40 hits for 36, and so does a boss.
- **Absorb Shield:** 230 max HP makes a shield of 11.5. Of a hit that armor reduced to 30, 11.5 comes off the shield and 18.5 off HP.

## Open

- How monsters' natures are spread over the zones. Each nature should stand out somewhere: if burial mounds are mostly Dread, Divine shines there.
- At which level natures unlock.
- How a player swaps natures. Expected: like passives, anywhere and with no restriction.
- The effects' exact values and durations.
- Divine's new personal effect, to discuss after the MVP (owner, 2026-12-29). Holy Might does nothing for a player without Heal. Ideas: reflect part of an enemy's attack, or enlarge the user's own shield.
