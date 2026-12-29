# Architecture Decision Records

This directory holds the record of *why* the platform is built the way it is.

An Architecture Decision Record (ADR) is a short document about one decision. It
says what forced a choice, what we chose, and what that choice now costs. The
format is Michael Nygard's, and it is deliberately small. An ADR is a page, not
a design document.

These records say why. How each system works today is in `docs/design/`, and
[its README](../design/README.md#where-a-new-fact-goes) says what goes where.

## The format

Every record has the same five parts. Start from `0000-template.md`.

- **Title** — a short phrase naming the decision, written as a statement.
- **Status** — `proposed`, `accepted`, `amended by NNNN`,
  `superseded by NNNN`, or `deprecated`.
- **Context** — what forced a choice: the pressure, the constraint, the thing
  that was broken. Write it without saying what you decided.
- **Decision** — what we chose, stated actively. "We will ..."
- **Consequences** — what is true now because of the choice. Both what it buys
  and what it costs. A record that lists no costs is usually not finished.

## The rules

**A decision is append-only.** Once a record is accepted, what it decided never
changes. Reality changing is not a reason to edit a record. It is a reason to
write the next one. Shortening the wording is the one edit to the content that
is allowed, because the decision, the date, the status and the links come
through it unchanged. Records 0001 to 0019 were cut that way on 2026-09-21, and
none of them changed its mind. A record takes two other edits: a status that
becomes `superseded by NNNN` or `amended by NNNN`, as the next rules say, and a
link whose file moved, which follows it.

**A changed decision gets a new record.** Set the old one's status to
`superseded by NNNN` and link forward to it. The new record links back. That
chain is the history of the project, and it is why a record stays in the
directory even after it turns out to be wrong. Records 0004 and 0008 are the
worked example.

**A record changed in part is amended, not superseded.** Its status becomes
`amended by NNNN`, since the rest still holds and a reader needs both records.
If NNNN does not say what it changed, a few words after the link do. Records
0030 and 0031 are the worked example.

**Numbers are sequential and never reused.** They are identifiers, not
priorities.

**Write one when the choice would be expensive to reverse**, or when the next
person would reasonably ask "why is it like this?". Data ownership, boundaries
between services, the identity model, and the shape of the build all qualify. A
choice you would happily redo in an afternoon does not.

**A record is at most 30 lines.** A record nobody reads is worse than one that
left something out. Cut the Context to the pressure itself, state the Decision
as a rule, and keep Consequences to short bullets naming real costs. Detail that
does not fit belongs in the commit message that carried the change.

## A note on these records

Records 0001 to 0011 were written on 2026-09-08, after the fact. The dates are
the dates of the decisions, not of the writing. Records 0004 to 0009 are
reconstructed from commit messages that argued the case at the time, and each
one names the commit it came from. Records 0010 and 0011 are reconstructed from
the working notes that recorded those decisions when they were made. Records 0001
to 0003 are reconstructed from the code alone, so their Context is the honest
reasoning behind the shape of the code rather than a transcript of a discussion.

Record 0048 was written after the fact too, on 2026-12-27, from the design file
that its commit had added.

## List the records

The file names carry the titles, and this shows every record with its status:

```bash
grep -m1 'Status:' docs/adr/0*.md
```

Numbers are the order of writing. A record written later can describe an earlier
choice, so its date says when it was decided. `0000-template.md` is no record.
