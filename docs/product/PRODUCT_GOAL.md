# Product goal (DRAFT, Peter: please edit)

> The Product Owner agent plans against this file. The vision, players, success criteria, non-goals and long-term
> goals are Peter's; the agents may only propose changes to them. The PO keeps "Current focus" moving itself: when
> it is reached, the PO opens a pull request that moves the next long-term goals into it (skill
> `.claude/skills/update-current-focus`); merging it accepts the new focus. Drafted from README.md.

## Vision
AISlopTeroids is the classic Asteroids reimagined as a fast, readable 3D first-person game in a wrap-around cube of
space: easy to pick up, hard to master, and good-looking with everything generated in code.

## Players
1. **Arcade players** who want quick runs, fair difficulty and a high-score chase.
2. **The maintainer** (Peter): the game is also the showcase and real-world test of EngineNamedScratch.

## Current focus (next releases)
- [ ] Polish and fairness of what exists (readability of threats, difficulty curve, feedback when hit)
- Use new engine features as they are released; report engine gaps the game runs into (standing)
- Keep `mvn verify` and the smoke runs green on every PR (standing)

## Success criteria
- Every change is covered by tests or a smoke run with a screenshot, and described for players.
- CI (`.github/workflows/build.yml`) stays green.
- A new player understands the controls and rules from the title screen and README alone.

## Long-term goals (PROPOSAL, Peter: accept, cut or reorder)

> Where the game should be in a year or two. These are horizons, not tickets: the PO only writes tickets from
> "Current focus". When the focus is reached, the PO proposes the next goals from this list, in this order, as the
> new focus (a pull request Peter merges) and marks goals (in focus) and (done). Peter reorders or cuts goals here.
> Each goal says what it builds on, so the order matters more than the dates.

North star: **AISlopTeroids 1.0 on Steam**: a polished arcade game with a short-run progression loop, co-op with
friends, achievements and leaderboards, and room for players' own content.

### Horizon 1: deeper arcade game (next few 0.x minors, no new technology)
1. **Enemy variety.** Today: the enemy ship and the scout. Add enemies that each ask for a different answer from the
   player, e.g. a *miner* that lays slow mines, a *swarm* of weak drones that circle you, a *tanker* that drags a rock
   at you, a *hunter* that only appears when you camp, and a wave-10 *carrier* (a big multi-part ship that launches
   drones). Each enemy is readable at a glance (shape, colour, sound) and on the radar. Ticket-sized, one per enemy.
2. **Game modes.** A mode is a rule set over the same world: **Classic** (today's game, the one with the best-score
   tables, kept pure), **Time Attack** (3 minutes, best score), **Survival** (one ship, endless waves),
   **Zen** (no enemies, no death, for relaxing), **Daily Challenge** (the same seeded run for everyone that day).
   First step: a mode selection on the title screen and per-mode best scores; Daily Challenge needs a seeded,
   reproducible `World` (also helps tests, replays and multiplayer).
3. **Achievements (local first).** Counted from the `GameEvent` stream into a persisted stats file; shown on a title
   screen page and as a toast in game. Behind a small `Achievements` interface so Steam can back it later
   (Horizon 4). Mix of skill ("clear wave 10 without hyperspace"), discovery ("destroy a scout by shooting
   through the wrap-around wall") and milestones ("1,000 rocks"). No grind-only achievements.

### Horizon 2: progression (new loop, still single player)
4. **Resource harvesting.** Destroyed asteroids drop pickups (ore, crystals, rare ones from small rocks or special
   veined asteroids) that drift and wrap like everything else, collected by flying through them or with a tractor
   beam. Gives a reason to fly close and a risk/reward choice between collecting and shooting.
5. **Ship upgrades.** Spend resources on upgrades: between waves in a **Run** mode (roguelite: pick 1 of 3 upgrades,
   lost at game over) and, optionally, permanently in a hangar. Weapons (spread, piercing, homing, charge shot),
   shield, thrust, hyperspace cooldown, radar range, tractor beam. Rule: **Classic stays upgrade-free**, so its best
   scores stay comparable.
6. **New ships.** Several player ships with a clear trade-off (fast and fragile, slow and armoured, one with
   strafing thrusters, one with a different weapon), unlocked by achievements or resources. Each has its own model,
   cockpit and sound. A save profile (separate from options and best scores) holds unlocks and resources.

### Horizon 3: assets, content and other players
7. **Use asset files.** Lift the "everything in code" rule where files are better: ship and enemy models (glTF),
   music and recorded sounds, fonts, store and title art. Keep generated content where it shines (rocks, star
   field, explosions) and keep the generators as fallbacks. The engine already loads glTF/OBJ, images, HDR and
   audio, and hot-reloads them. Rules: every asset has a recorded licence and source (`assets/CREDITS.md`), sources
   (e.g. `.blend`) are kept next to exports, the repository stays buildable without external tools, and big binaries
   go through Git LFS.
8. **User-generated content.** In steps, data only, never code (no jars or scripts):
   (a) `tuning.properties` already exists: share it as a named "rule set";
   (b) data-driven definitions of ships, enemies, waves and modes (files instead of constants), which also makes
   the game itself easier to balance;
   (c) a `mods/` folder whose files override or add models, textures, sounds and definitions (the engine's asset
   roots already support this);
   (d) Steam Workshop (Horizon 4). Modded games are marked like "CUSTOM TUNING" and get their own score tables.
9. **Multiplayer.** First **co-op on a listen server** (one player hosts, 2–4 players, LAN or direct IP): shared
   arena, shared waves, shared or separate lives. The engine's `engine.net` is built exactly for this (UDP,
   replication, client prediction, lag compensation, encryption). Then **versus** modes (deathmatch, "last ship
   flying", race for resources) once co-op is solid. Online play across the internet without port forwarding needs
   NAT traversal or a relay: Steam Networking (Horizon 4), or an engine request. Every multiplayer feature gets a
   headless test with a server and clients in one process.

### Horizon 4: release on Steam (target for 1.0)
10. **Steam release.** Steamworks support (achievements, leaderboards, cloud saves, rich presence, invites,
    networking, Workshop) comes from the engine, where it is a long-term goal of its own; the game uses it once an
    engine release has it, through the `engine-upgrade` ticket, and keeps building and running without Steam (CI,
    itch.io). The game's side is product work: Steam Deck verified (gamepad everywhere, readable at 800p, Linux
    build), leaderboards per mode and difficulty, store page, capsule art, trailer, price, Early Access or not,
    localization (at least English and German), signed macOS/Windows builds.
    Decided (Peter):
    - The name stays **AISlopTeroids**.
    - Steam's AI-use disclosure and the store submission are done by hand by Peter; no tickets.
    - No `engine-request` for Steam for now: it is already on the engine's roadmap.

## Proposed changes to players and non-goals (if the long-term goals are accepted)
- Players gain: **co-op friends** (Horizon 3), **progression players** who like runs and unlocks (Horizon 2), and
  **modders** (Horizon 3).
- Non-goals "Asset files" and "Online multiplayer (for now)" are replaced by the ones below.

## Non-goals
- Engine code inside the game: general needs go to the engine as requests.
- Asset files before Horizon 3 (until then, everything stays generated in code).
- Online multiplayer before Horizon 3; competitive/ranked netcode at any time (the engine targets co-op).
- Code mods (jars, scripts): user content is data only.
- Pay-to-win, microtransactions, loot boxes; Classic mode never depends on unlocks.
