---
name: update-current-focus
description: Product Owner only. Checks whether the "Current focus" of docs/product/PRODUCT_GOAL.md is reached and, if so, moves the next long-term goals into it through a pull request for Peter. Run once per PO run, after re-prioritizing the backlog.
user-invocable: false
---
# Update the current focus

The "Current focus" section of `docs/product/PRODUCT_GOAL.md` is the only part of that file the PO may change, and
only with this procedure. Vision, Players, Success criteria, Non-goals and the text of the long-term goals belong to
Peter: propose changes to them in your summary, never edit them.

## The section's shape
```markdown
## Current focus (next releases)
- [ ] <outcome in player terms> (goal <n>)          <- a focus item, from long-term goal n
- [x] <outcome> (goal <n>): reached with #12, #15   <- reached, waits to be cleared
- <ongoing rule> (standing)                          <- never ticked, never removed
```
In "Long-term goals", a goal being worked on ends with **(in focus)**, a delivered one with **(done)**.

## 1. Is an item reached? (every run)
For each unticked, non-standing focus item:
- Find its tickets: issues whose body has `Focus | <item>` or "(goal <n>)" (`gh api "repos/ad0bert/AISlopTeroids/issues?state=all&per_page=100"`).
- It is **reached** when all of these hold:
  - it has at least one ticket, and every ticket for it is closed as completed (merged PR), none open, none
    `status:blocked`;
  - each outcome its long-term goal names for this step is in README.md or the code on main (check, don't assume);
  - you would not write another ticket for it now (no QA "suggestion", community issue or idea that still belongs
    to it).
- If not reached and no ticket is open for it, that is a backlog gap: write the next ticket for it (step 2 of your
  agent rules), don't tick it.

## 2. Is the focus reached?
The focus is reached when every non-standing item is reached (or there are none). If it is not, stop here and edit
nothing: items reached so far are ticked in the focus PR later; name them in your summary.

## 3. Choose the next focus
- Take goals from "Long-term goals" **in their listed order**: the first ones not marked (done) or (in focus).
  Never skip a goal whose prerequisites (named in its text or its horizon) are delivered; never pick from a later
  horizon while the earlier one has goals left, unless an earlier goal is blocked on the engine (then say so).
- 1 to 3 items, small enough to be done in about 2 to 4 releases. A large goal becomes one focus item for its first
  slice (e.g. "Game modes: mode selection, Classic and Time Attack (goal 2)"); its later slices come back as the
  next focus.
- A goal from the list only. If no goals are left, or the next one needs a non-goal lifted, change nothing and
  ask Peter in your summary.
- Write each item as an outcome a player notices, ending with "(goal <n>)".

## 4. Edit the file (in a separate worktree, never in the session's working tree)
Look for an open focus PR first:
`gh api "repos/ad0bert/AISlopTeroids/pulls?state=open&per_page=100"`, entries whose `head.ref` starts with `po/focus-`.
```bash
git fetch -q origin main
# no open focus PR: a new branch from main
git worktree add -b po/focus-$(date +%Y%m%d) /tmp/po-focus origin/main
# an open focus PR on po/focus-<date>: continue it
git fetch -q origin po/focus-<date> && git worktree add -B po/focus-<date> /tmp/po-focus origin/po/focus-<date>
git -C /tmp/po-focus merge -q --no-edit origin/main
```
In `/tmp/po-focus/docs/product/PRODUCT_GOAL.md`, change only:
- the "Current focus" list: tick reached items with their tickets; if the focus is reached, remove the ticked
  items and add the new ones; keep the standing items as they are, last;
- the markers in "Long-term goals": (in focus) for the new items' goals, (done) for a goal whose every part has been
  in focus and reached (only the last slice marks it done).
Nothing else, not even wording or typos (mention those in your summary).

## 5. Hand it to Peter
```bash
git -C /tmp/po-focus add docs/product/PRODUCT_GOAL.md
git -C /tmp/po-focus commit -qm "Product goal: <next focus in a few words>"
git -C /tmp/po-focus push -q -u origin po/focus-<date>
git worktree remove --force /tmp/po-focus
```
- Keep at most one open focus pull request. Continuing one: the push updates it; comment what changed. Otherwise
  create it:
  `gh api repos/ad0bert/AISlopTeroids/pulls -f title="Product goal: next focus" -f head=po/focus-<date> -f base=main -F body=@/tmp/focus-pr.md`
- Body: what was reached (items, tickets, PRs), the new items and the long-term goals they come from, why these
  and why now, and "Peter: merge to accept; edit or close to change it." End with
  "(proposed by the project's PO agent)".
- Never force-push, never push to main, never merge. If a push is refused, put the full new section in your
  summary instead.
- Until Peter merges it, plan against the proposed focus, so the next tickets are already in its direction. If he
  closed it unmerged, go back to the focus on main, read his comment, and don't propose the same again.
- A tick without a change of focus needs no PR of its own: leave it for the next focus PR (or add it to the open
  one).

## 6. Report
In your summary: items reached, the new focus (or why the focus stays), and the PR link.
