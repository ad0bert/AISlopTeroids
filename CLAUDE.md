# AISlopTeroids: notes for Claude

A 3D first-person Asteroids game in Java 25 / Maven, built on the EngineNamedScratch engine
(github.com/ad0bert/EngineNamedScratch). Read README.md (Play, Rules, Tuning, Build and run, Code) first.
Everything (meshes, textures, sounds) is generated in code: no asset files.

## Commands
- `mvn -q verify`: tests (includes a headless game test, no GPU needed). Must pass before any hand-off.
- `mvn -q package`: `target/dist/ai-slop-teroids.jar` (+ `lib/`).
- The engine at `<engine.version>` (pom.xml) must be in ~/.m2. In cloud sessions `.claude/hooks/setup-env.sh` builds
  it from the engine's public repository (clone kept in `~/engine-src`), like CI does.
- Smoke run with a screenshot (no display needed; install once per session:
  `apt-get install -y -qq xvfb libgl1-mesa-dri`):
  ```bash
  mkdir -p target/qa && timeout 300 xvfb-run -a -s "-screen 0 1280x800x24" java -Dengine.debugGL=true \
    -Dengine.exitAfterFrames=600 -Dengine.captureMouse=false -Dengine.userDir=target/qa/profile \
    -Dengine.screenshot=target/qa/play.png -Daislopteroids.autopilot=true -jar target/dist/ai-slop-teroids.jar
  ```
  Then open the PNG with Read. `-Daislopteroids.showOptions=true` shows the options panel instead;
  `-Daislopteroids.startPitch=180` (degrees, nose up) starts the first ship upside down, to check the HUD while looping.

## Conventions
- UTF-8, 2-space indent, final newline (.editorconfig).
- Player-visible changes are described in README.md (Play / Rules / Tuning) and get a "Release note" in the PR.
- Release notes files (`release-notes/v<version>.md`) are written at release time, not in ticket PRs.
- Never commit `target/`, jars, screenshots or logs.

## Agent workflow (PO -> Developer -> QA), runs in Claude Code cloud sessions
Roles live in `.claude/agents/`: `product-owner`, `developer`, `qa-tester`.
- Product goal: `docs/product/PRODUCT_GOAL.md` (owned by Peter). Its "Current focus" is kept moving by the PO
  (skill `update-current-focus`): when reached, the PO opens a `po/focus-<date>` PR with the next long-term goals. Ticket body: `docs/product/TICKET_TEMPLATE.md`.
- **The backlog is GitHub issues** of ad0bert/AISlopTeroids. Nothing about tickets is kept in files.
- GitHub access only with `gh api` (REST) on this repository. `gh issue` / `gh pr` use GraphQL, which cloud sessions
  block, and the engine's GitHub API is out of reach (read the engine through `~/engine-src`). Never PUT or DELETE.
  Send issue, PR and comment bodies from a file with `-F body=@file`: `-f body=@file` posts the literal path.

### Labels
| Label | Meaning |
|---|---|
| `type:story`, `type:bug` | a ticket written by the PO (community issues have no type label) |
| `P1`, `P2`, `P3` | priority: must / should / could |
| `size:S`, `size:M`, `size:L` | effort; L gets split |
| `status:todo` -> `status:in-progress` -> `status:ready-for-qa` -> `status:done` | the flow; exactly one per ticket |
| `status:rejected` | QA failed it: back to the developer (report on the PR) |
| `status:blocked` | unclear, impossible, or waiting for an engine change |
| `triaged` | a community issue the PO has answered |
| `engine-upgrade` | the ticket that moves the game to a newer engine release |
| `engine-request` | a request for the engine, written by the PO; the Action copies it to the engine repository |
| `engine-requested` / `engine-closed` | set by the Action: copied to the engine / the engine issue was closed |
| `release` | the one open release proposal, kept up to date by the PO |

### Flow
1. PO triages community issues, writes tickets, watches the engine, requests engine changes, sets priorities.
2. Developer takes the top ticket, works on branch `ticket/<n>-<slug>`, opens a PR with "Closes #<n>",
   sets `status:ready-for-qa`. Never pushes to main, never merges.
3. QA checks out the PR branch, runs tests and smoke runs, comments the report on the PR, sets `status:done` or
   `status:rejected`.
4. Peter reviews and merges PRs. Merging closes the ticket (and the community issue it came from).

### The engine
- The game uses the engine release in pom.xml `<engine.version>`; it never depends on unreleased engine code.
- New engine release -> the PO keeps one `engine-upgrade` ticket with what matters to the game.
- The game needs something general from the engine -> the PO opens an `engine-request` issue here;
  `.github/workflows/engine-requests.yml` copies it to ad0bert/EngineNamedScratch (labelled `from:AISlopTeroids`)
  with the `ENGINE_ISSUES_RW` secret, links both ways, and reports back when the engine issue is closed.
  Game-specific things are never engine requests.

### Releases
- Versions `MAJOR.MINOR.PATCH`, tags `v<version>`. Pushing a tag runs `.github/workflows/release.yml`
  (builds for Linux, macOS, Windows and a GitHub release titled and described by `release-notes/<tag>.md`).
  Only Peter pushes tags.
- Bumps while 0.x: new gameplay, features, an engine upgrade with visible changes, or anything that resets saved
  options or high scores -> next minor (0.7.0 -> 0.8.0); only fixes and polish -> next patch (0.7.0 -> 0.7.1).
  From 1.0 on: incompatible saves -> major, features -> minor, fixes -> patch. 1.0 is Peter's call.
- main's pom version is the next planned version with `-SNAPSHOT`.
- Flow: the PO keeps one open `release` issue -> Peter approves (comment) -> the developer prepares
  `release/v<X.Y.Z>` (notes file, pom SNAPSHOT version) as a PR -> Peter merges and pushes the tag -> the PO closes
  the issue.
- Checklist (in the release issue): included PRs merged; `mvn verify` green on main; notes file in the release PR;
  release PR merged; tag pushed; workflow green; issue closed.

### Running a sprint (cloud session at claude.ai/code on this repository)
> Run one sprint. 1) Use the product-owner agent to triage open GitHub issues, check the engine, and update the
> backlog, with at most 3 new tickets. 2) For each of the top 3 tickets in status:todo or status:rejected, use the
> developer agent to implement it, then the qa-tester agent to verify it. If QA rejects, give it back to the
> developer once, then QA again. 3) Run the product-owner on the QA results and the release proposal.
> 4) Summarize: PRs ready for my review, rejected and blocked tickets, engine news and requests, the proposed next
> version, and anything I must check by hand (sound, gamepad, feel).

Preparing a release once you agree with the proposal:
> Use the developer agent to prepare the release from the open release issue.

### Cloud environment
- No GPU, sound device or display: Xvfb + Mesa software OpenGL for smoke runs; sound and gamepads cannot be tested.
- `.claude/hooks/setup-env.sh` (SessionStart) installs JDK 25 if missing and builds the engine version from pom.xml.
