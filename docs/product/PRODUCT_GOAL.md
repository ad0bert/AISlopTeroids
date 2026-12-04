# Product goal (DRAFT, Peter: please edit)

> The Product Owner agent plans against this file. The vision, players and non-goals are yours to set;
> the agents may only propose changes. Drafted from README.md.

## Vision
AISlopTeroids is the classic Asteroids reimagined as a fast, readable 3D first-person game in a wrap-around cube of
space: easy to pick up, hard to master, and good-looking with everything generated in code.

## Players
1. **Arcade players** who want quick runs, fair difficulty and a high-score chase.
2. **The maintainer** (Peter): the game is also the showcase and real-world test of EngineNamedScratch.

## Current focus (next releases)
- [ ] Polish and fairness of what exists (readability of threats, difficulty curve, feedback when hit)
- [ ] Use new engine features as they are released; report engine gaps the game runs into
- [ ] Keep `mvn verify` and the smoke runs green on every PR

## Success criteria
- Every change is covered by tests or a smoke run with a screenshot, and described for players.
- CI (`.github/workflows/build.yml`) stays green.
- A new player understands the controls and rules from the title screen and README alone.

## Non-goals
- Asset files (everything stays generated in code).
- Online multiplayer (for now).
- Engine code inside the game: general needs go to the engine as requests.
