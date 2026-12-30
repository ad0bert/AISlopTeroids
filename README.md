# AISlopTeroids

The classic Asteroids as a 3D first-person game, built on
[EngineNamedScratch](https://github.com/ad0bert/EngineNamedScratch). You fly a ship through a cube of space that wraps
around on every side. Big rocks split in two when shot, small ones shatter, and now and then an enemy ship shows up
and shoots at you. Pick Easy, Normal or Hard on the title screen; each keeps its own table of the ten best games.

The graphics are kept simple: lumpy, cratered rocks (twelve different shapes) with a rock texture and a bump map,
worn, polished enemy ships that reflect the space around them and blow up in fire, smoke and wreckage, glowing
shots, a star field. Everything (meshes, textures, sounds) is generated in code; the repository
has no asset files.

## Play

| Control | Keyboard and mouse | Gamepad |
|---|---|---|
| Steer | mouse | right stick |
| Thrust / brake | `W` / `S` (or arrows up / down) | left stick up / down |
| Fire | left click or `Ctrl` (hold for rapid fire, until the laser is flat) | `RB`, `RT` or `A` |
| Hyperspace | `E` | `B` or `LB` |
| View (cockpit, no cockpit, behind the ship) | `V` | `Y` |
| Pause | `P` (or `Esc` to free the mouse) | `Start` |
| Quit to the title screen | `Q` in the pause menu or after the game | `Back` |
| Quit the game | `Q` or `Esc` on the title screen | `Back` on the title screen |
| Difficulty | `Left` / `Right` on the title screen | d-pad |
| Options | `O` on the title screen or in the pause menu | |
| Fullscreen | `F11` | |
| Debug text (frame times too) | `F3` | |

The ship's engine pushes only ahead, so to fly somewhere you turn the ship towards it. Once up to speed it keeps
drifting for a long while when you let go of thrust; brake with `S` to stop. The ship turns after the mouse with a
little inertia. There is no floor or sky and no up or down limit: keep pulling the mouse (or the right stick) up or down
and the ship loops all the way round. Steering is always relative to the ship, so after half a loop, upside down,
moving the mouse right still turns the view to the right. There is no roll control.

The options panel (`O`) has mouse sensitivity, inverted mouse Y, gamepad rumble, volume, effects volume, ambience
volume, fullscreen, vsync, graphics quality, the radar, the view and the threat warning ("Markers and sound", "Sound
only" or "Off"). Changes take effect at once and are saved in your user config directory. `O` again or Done closes
it, as the hint on a dark strip under the panel says (readable on small windows too).

There are three views; `V` switches between them in the game:

- **Cockpit:** you look out through a bubble of clear glass that catches the light towards its edges, with a low
  dashboard round the bottom and the frame's arch across the top corners, thin teal lines glowing along them. Your
  speed (digits over a bar) and the hyperspace charge (a bar that pulses when the jump is ready) are lit on the glass
  above the dashboard, with a dashed ring round the crosshair. Your shots rise from the guns below the dashboard and
  close in on the crosshair.
- **No cockpit:** the same seat with a clear view; speed and hyperspace are at the bottom left.
- **Behind the ship:** you see your whole ship: a long teal fuselage with an engine at its tail that flames while you
  thrust, four chrome wings spread in an X, and a steering thruster at each wingtip that puffs gas while the ship
  turns (the left wing's turning right, the lower ones turning up). Its shots leave the guns at the four wingtips in
  turn. The crosshair is where the shots go.

When your ship is hit, the view pulls back and you watch it break up; the next ship brings you back to your view.
Until it does, the speed, hyperspace and laser readouts are hidden.

Graphics quality (Low, Medium, High) is for slower computers: Medium blends see-through things more simply and makes
fewer pieces, specks and sparks in explosions; Low also turns off the glow (bloom), edge smoothing, the ambient
occlusion (the shade in the rocks' craters and creases) and the light of explosions, and makes fewer pieces still. The
reflections on the ships stay at every level.

On a gamepad whose motors can be driven, the pad rumbles when your ship blows up, when you jump through hyperspace, when
rocks and enemy ships blow up near you (less the further away they are) and lightly with every shot. Turn it off in
the options.

Ambience: the title screen has a warm, breathing pad with a soft, low synth arpeggio inside it. In the game, a darker drone plays, the engine hums while you thrust
(louder and higher with the stick pushed further), and a low throb swells while an enemy ship is around.

### Rules

The numbers below are for Normal.

- **Asteroids:** a big asteroid (20 points) splits into two small ones when hit, and a small one (50 points) is
  destroyed. The first wave has 10 big rocks, and each wave has one more. The next wave starts when you clear
  the rocks, or anyway 35 seconds after the last one started, on top of the rocks still left. The countdown to it shows
  next to the wave number, amber for the last 5 seconds. If you fall behind and more rocks than 40 are left when it
  runs out (a big rock counts 2, a small one 1), the next wave waits, the HUD showing `NEXT WAVE HELD (42/40)` in
  steady amber instead of the countdown (the rocks left, counted the same way, against the limit), until you have shot
  them down to 40. The countdown pauses while your next ship is on its way, and goes on once the ship is back; if it
  has already run out and the arena is no longer crowded, the HUD shows `NEXT WAVE WITH YOUR SHIP` and the wave comes
  as the ship is back; a wave that starts then because you cleared the rocks keeps clear of the middle, where the
  next ship appears.
- **Enemy ship:** it appears every 20–35 seconds, a little sooner with every wave (down to 40% of that), darts
  around, and fires at you twice a second. Its shots are slower than yours but accurate, so keep moving. Each hit is
  worth 100 points, and the third hit destroys it for 1000. It leaves after 25 seconds: "ENEMY SHIP LEAVING" shows
  5 seconds before, and "THE ENEMY SHIP LEFT" once it is gone. A red marker on screen shows where it is, with a pip
  after its label for every hit it still takes (three at first, four on Hard), counting down to one pip at its last
  hit, and so does its arrow at the edge when it is out of view. An enemy that one hit destroys from the start (a
  scout) has no pips.
- **Scout:** from wave 5 on, about half the enemy ships are scouts instead: small, yellow and quick. It turns often, aims
  worse and fires less, and half the time it sees your shot coming and swerves. One hit destroys it, for 1500 points.
  It leaves after 15 seconds, with "SCOUT LEAVING" 5 seconds before and "THE SCOUT LEFT" after.
- **Lives:** you have 3 ships, and every 10,000 points bring another. Touching a rock or the enemy ship, or being hit
  by its shot, costs one; the message says what got you (for example "SHIP LOST: HIT BY A ROCK", with the points
  if you rammed the enemy ship) and stays until the next ship appears, other messages showing below it; the game-over
  screen names what destroyed your last ship. When the ship that appears is your last one, "LAST SHIP" shows for 2.5
  seconds, and the `SHIPS ▲` readout in the top right turns amber for as long as you fly your last ship (green again
  once an extra ship comes). The next ship appears in the middle after 2 seconds, once no rock or
  enemy ship is within 25 m of it ("WAITING FOR A CLEAR SPACE" shows meanwhile); if the middle stays busy, it comes
  anyway 5 seconds later. Every ship, the first one too, is shielded for 3 seconds. Under the crosshair the HUD counts
  the shield down in whole seconds ("SHIELD 3", "SHIELD 2", "SHIELD 1", blinking in the last second); when it runs
  out, a soft falling tone sounds and "SHIELD DOWN" shows in amber for a second: from then on you can be hit.
- **Laser:** every shot takes a charge from the laser's battery. A full one holds 35 shots (42 on Easy, 32 on Hard), and
  holding fire empties it in between 5 and 6 seconds. It recharges only while you let go of fire: it starts about a
  third of a second after, and takes a little under 5 seconds from flat to full. With a flat battery, fire only gives a
  dry buzz. Every new ship comes with a full one. In the cockpit, the battery is the bar under the hyperspace bar on
  the glass; in the other views it is `LASER` at the bottom left.
- **Hyperspace:** `E` jumps your ship to a random place in the arena and stops it. It gets you out of a tight spot,
  but you might come out somewhere worse, and it needs 8 seconds before the next jump. It never puts you inside a rock
  or the enemy ship (it comes out at least 15 m from them), but it may still put you next to trouble, with a rock or a
  shot already on its way.
- **Difficulty:** Easy has fewer and slower rocks, 40 seconds between waves and a next wave that already waits above 30 rocks left, a slower enemy that aims worse and comes less often, scouts only from
  wave 7, and an extra ship every 7,500 points. Hard has more and faster rocks, 30 seconds between waves and a next wave that only waits above 60 rocks left, an enemy that is quicker, sharper, takes
  four hits and comes more often, scouts from wave 3, a 2-second shield, and an extra ship every 15,000 points.
- **Best scores:** a game that makes the ten best of its difficulty asks for your name (type it, then Enter).
  A click (or `A` on a gamepad) saves the name or starts the next game too, but only once you have stopped firing for a
  second, so shots fired as the last ship is lost skip nothing. The hint on the screen offers the click only when it works.
  The tables are on the title screen, in turn with the controls, and are kept in your user data directory.
- **Finding things:** the radar in the bottom right shows every rock and the enemy ship around you, seen from above
  with your view pointing up. A line from each blip shows whether it is above or below you. The blips and lines grow
  with the window, as the radar does (twice the size at 1440p, three times at 4K). When only three rocks are left,
  each gets a marker on screen, or an arrow at the edge when it's behind you. Its copies beyond the arena's walls get
  brackets too while they are on screen, fainter as they fade; the arrow shows only while no copy of it is on screen,
  and points to the nearest one. The enemy ship is marked the same way. All markers are drawn over the radar. Every
  marker's label (and its pips) sits on a dark, see-through backing, so it reads over the bright cockpit dashboard
  too, and stays whole on screen when the marked thing is near an edge (above its brackets near the bottom). In a
  bigger window the brackets, the arrows, the pips and the backing grow with the label's text (twice the size at
  1440p, three times at 4K), and so does the crosshair. A rock or an enemy shot that will hit you within 1.5 seconds
  if nothing changes course gets a red bracket, or a red arrow at the edge of the screen when it's out of view,
  labelled with the seconds left (a rock that is one of the last three then shows only this red marker); on the radar
  it is red with a square ring around it (enemy shots show on the radar only then), and a short double beep sounds
  when a new one comes (at most once a second). While your ship is shielded, you are only warned of what will still
  hit it once the shield is gone. The "Threat warning" option turns the red markers off ("Sound only": just the beep)
  or the whole warning ("Off"); either way your best scores count as usual.
- **Wrap-around:** the arena is a cube 240 m across, and it wraps around: what leaves on one side comes back on the
  other. You see through its walls: everything is drawn where it is nearest to you and again at its copies beyond the walls, up to about 250 m away,
  fading out from 210 m (just past the arena's farthest corner, so the nearest copy of anything is always solid). So
  you never see a wall, and things come out of the distance instead of popping up; a faded rock is the copy of one you
  can see more clearly in another direction. Your shots reach about 77 m.

### Tuning (playtesting)

The numbers in the rules above are defaults. Speeds, timings, wave sizes, the enemy ships, scores, extra ships,
hyperspace and the arena size can all be changed without rebuilding:

1. Start the game once. It writes `tuning.example.properties` into your config directory, listing every value with its
   default (Normal's, with Easy's and Hard's in brackets where they differ), what it does and its limits
   (the smallest value, the largest if there is one, and whether it must be a whole number):
   - Linux: `~/.config/ai-slop-teroids`
   - macOS: `~/Library/Application Support/ai-slop-teroids`
   - Windows: `%APPDATA%\ai-slop-teroids`
2. Copy it to `tuning.properties` in the same folder, remove the `#` in front of the lines you want to change, and edit
   the values. For example, `ship.maxSpeed = 35` or `enemy.fireInterval = 2.5`.
3. Start a new game. The file is read again for every game, so restarting the program isn't necessary.

Values in the file apply on top of the chosen difficulty, whichever it is. A value at its Normal default changes
nothing, on any difficulty: Easy and Hard keep their own. While values differ from the difficulty's, the game shows
"CUSTOM TUNING" and doesn't record best scores. The title screen shows the first unknown key or unusable
value, which keeps its default. Delete the file to play as released.

## Build and run

You need JDK 25 and Maven. The game depends on the engine, `io.github.ad0bert:engine-named-scratch` (version in
`pom.xml`). Get it in one of two ways:

**Build the engine yourself (no credentials needed).** This is what CI does:

```bash
git clone --branch v0.15.0 https://github.com/ad0bert/EngineNamedScratch.git
cd EngineNamedScratch
mvn -q versions:set -DnewVersion=0.15.0 -DgenerateBackupPoms=false
mvn -q install -DskipTests -pl engine -am
```

**Or from GitHub Packages.** Add a `github` server to `~/.m2/settings.xml` with your GitHub user name and a token that
has `read:packages`, then build with `-Pgithub-packages`.

Then:

```bash
mvn package                              # tests, then target/dist/ai-slop-teroids.jar (+ lib/)
java -jar target/dist/ai-slop-teroids.jar
mvn package -Pjpackage                   # also target/jpackage: the game with its own Java runtime
```

`-Daislopteroids.autopilot=true` starts straight in a game that flies and shoots by itself, and `-Daislopteroids.showOptions=true`
opens the options panel at start. `-Daislopteroids.view=COCKPIT`, `CLEAR` or `CHASE` starts the game in that view, and
`-Daislopteroids.startPitch=<degrees>` starts the first ship pitched that far nose up (180: upside down, 90: straight up;
a bad value starts level). All are handy for screenshots.
The engine's system properties (`engine.fullscreen`, `engine.vsync`, `engine.screenshot`, ...) work too. CI runs the
title screen and an autopilot game under Xvfb and keeps the screenshots as an artifact; `HeadlessGameTest` runs the
same screens on the engine without a window as part of `mvn test`.

## Releases

Push a tag like `v0.1.0` to release that version (`.github/workflows/release.yml`). The workflow builds the game with its
own Java runtime on Linux, macOS and Windows, plus a runnable jar, and attaches them all to a GitHub release once every
build has succeeded. The release's title and description come from `release-notes/<tag>.md`; write that file before
tagging. Actions → release → Run workflow, with a tag, publishes an existing tag again.

## Code

| | |
|---|---|
| `aislopteroids.model` | The rules, without rendering: `World` (arena, asteroids, bullets, enemy ships, ship, waves, score) steps by a fixed time step and reports `GameEvent`s, with its numbers from a `Tuning` (a `Difficulty`'s values, plus `tuning.properties`). Deterministic for a seed and a tuning, and unit-tested. |
| `WorldView` | Mirrors a `World` with engine entities, drawn at their nearest wrap-around copy and at the copies beyond the walls, which fade out far away (`shaders/far.frag`, `Art.far`); turns events into debris and sounds. |
| `TitleState`, `PlayState`, `PauseState`, `GameOverState` | The screens, as engine game states. `TitleState` and `PlayState` are `LevelState`s that own the scene. `GameOverState` takes the name for the score table. |
| `RockArt` | The rocks' shapes (a sphere pushed in and out by random lumps and craters, one per seed) and their surface: a seamless height field turned into a colour texture and a bump map. Also the sharp-edged chips and the dust cloud a rock breaks into (`Debris`, `Dust`). |
| `ShipArt` | The ships' parts, turned on a lathe from profiles (the enemies' hulls, rim band, domes, engine plate, the player's fuselage), and the space around everything as a sky image (a sun, a planet's blue shine, a faint nebula) for the polished hulls to reflect. Also the hulls' wear (plates, rivets, grime, scratches) and the torn pieces of hull a ship blows up into (with `Blast` for its fire and `Flash` for its light). |
| `CockpitArt`, `GlassDisplay` | The cockpit seen from inside: the glass canopy (an ellipsoid), the arch of its frame, the dashboard and the glowing lines along them; and the readouts lit on its glass (seven-segment speed, the hyperspace bar, the ring round the crosshair). |
| `Art`, `Sounds` | Meshes, materials and synthesized sounds (effects and seamless ambience loops), made once at start-up. |
| `Hud`, `HudMessages`, `Radar`, `ThreatWarning` | Text, the messages in the middle (the cause of a lost ship kept until the next one, news below it), crosshair, on-screen markers for the enemy ship, the last rocks and what is about to hit the ship (`World.threats`), score tables, the radar, and when to beep a warning. |
| `HighScores` | The ten best games of each difficulty, kept in the scores file. |
| `Quality` | The graphics quality levels: what each switches in the renderer, and how much of the bursts it keeps. |
| `View` | The three views: the cockpit, no cockpit, and behind the ship. |
| `Options`, `SettingsState` | The player's options (saved with the engine's `Settings`) and the panel that edits them (engine `Gui`). |
