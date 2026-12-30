package aislopteroids;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

import aislopteroids.model.Boss;
import aislopteroids.model.Controls;
import aislopteroids.model.Difficulty;
import aislopteroids.model.GameEvent;
import aislopteroids.model.Ship;
import aislopteroids.model.Threat;
import aislopteroids.model.World;
import engine.audio.AudioBus;
import engine.audio.AudioSource;
import engine.core.Engine;
import engine.core.LevelState;
import engine.ecs.Entity;
import engine.input.InputState;
import engine.render.Camera;
import engine.render.MeshRenderer;
import engine.render.UiCanvas;

/**
 * A game in progress: the player's ship is the camera. Mouse (or right stick) steers, the ship turning after it with
 * some inertia; W thrusts ahead along where it points and S brakes, click or Ctrl fires, E jumps through hyperspace.
 * The ship keeps drifting after letting go of thrust, as in the original.
 *
 * <p>
 * {@code -Daislopteroids.autopilot=true} flies by itself (turning and firing), for screenshots and smoke tests.
 */
final class PlayState extends LevelState {
  private static final float STICK_DEGREES_PER_SECOND = 140f;
  /** With this many rocks or fewer left, each gets an on-screen marker, so the last ones are easy to find. */
  static final int MARK_ROCKS_BELOW = 4;

  private final AISlopTeroidsGame game;
  private final boolean autopilot = Boolean.getBoolean("aislopteroids.autopilot");
  private World world;
  private WorldView view;
  private Entity camera;
  private final Turning turn = new Turning();
  private boolean wasCaptured;
  /** Played with changed numbers from tuning.properties: labelled, and it sets no best score. */
  private boolean custom;
  private Difficulty difficulty;
  private float time;

  private final HudMessages messages = new HudMessages();
  /** What destroyed the last ship lost, for the game-over screen. */
  private GameEvent.Cause lostTo;
  private float flash;
  private float warpFlash;
  /** When the ship's shield last went down, for the brief "SHIELD DOWN" under the crosshair. */
  private float shieldDownAt = Float.NEGATIVE_INFINITY;
  /** Seconds "SHIELD DOWN" stays under the crosshair. */
  static final float SHIELD_DOWN_SHOWN = 1f;
  /** Where the player looks and fires: the ship's turn. In the first-person views it is the camera's too. */
  private final Quaternionf aim = new Quaternionf();
  /** The player's ship from inside: child of the camera, hidden while the ship is gone or in another view. */
  private Entity cockpit;
  private GlassDisplay glass;
  /** The player's whole ship, shown in the view from behind it. */
  private Entity playerShip;
  /** The fire out of its engine while it thrusts ahead. */
  private Exhaust exhaust;
  /** The view from behind the ship: how far behind and above it the camera is, and where the crosshair meets the
   * line of fire (this far ahead of the ship). */
  static final float CHASE_BACK = 5.5f;
  static final float CHASE_UP = 1.7f;
  static final float CHASE_AIM = 45f;
  /** The player's ship model is made with a radius of about 1.2; this brings it to the ship's size. */
  static final float PLAYER_SCALE = 0.85f;
  /** Seconds the camera takes to pull back from a destroyed ship, and how far back and up it goes. */
  static final float DEATH_PULL = 0.9f;
  static final float DEATH_BACK = 11f;
  static final float DEATH_UP = 3.5f;
  /** Where the ship was destroyed, the way it was facing then, and when (-1: it is flying). */
  private final Vector3f deathAt = new Vector3f();
  /** Where the camera was then (behind the ship in the view from behind). */
  private final Vector3f deathFrom = new Vector3f();
  private final Vector3f deathBack = new Vector3f();
  private final Vector3f deathUp = new Vector3f();
  private final Quaternionf deathView = new Quaternionf();
  private float deathTime = -1f;
  /** Ambience that follows the game: the engine (by speed) and a throb while an enemy ship is about. */
  private AudioSource hum;
  private AudioSource danger;
  /** Rocks and enemy shots about to hit the ship (none while it is gone), and when to beep for them. */
  private List<Threat> threats = List.of();
  private final ThreatWarning warning = new ThreatWarning();
  /** How many warning beeps were played. */
  private int beeps;
  /** The markers around the ship, whose labels make room for each other. */
  private final Markers markers = new Markers();
  private static final float[] ENEMY_RED = { 1f, 0.3f, 0.25f };
  private static final float[] SCOUT_AMBER = { 1f, 0.7f, 0.15f };
  private static final float[] ROCK_GREY = { 0.85f, 0.85f, 0.9f };

  private final Vector3f forward = new Vector3f();
  private final Vector3f thrust = new Vector3f();
  private final Vector2f stick = new Vector2f();

  PlayState(AISlopTeroidsGame game) {
    this.game = game;
  }

  @Override
  protected void build(Engine engine) {
    this.difficulty = this.game.options().difficulty;
    // -Daislopteroids.view=COCKPIT, CLEAR or CHASE: start in that view (screenshots)
    final var view = System.getProperty("aislopteroids.view");
    if (view != null) {
      this.game.options().view = View.parse(view, this.game.options().view);
    }
    this.custom = this.game.loadTuning().custom();
    this.world = World.newGame(System.nanoTime(), this.game.tuning().tuning());
    this.view = new WorldView(engine, this.game.art(), this.game.rumble());
    this.camera = this.game.art().addBackdrop(engine.scene());
    final var art = this.game.art();
    this.cockpit = new Entity("cockpit");
    this.cockpit.transform().setParent(this.camera.transform());
    engine.scene().add(this.cockpit);
    addParts(engine, this.cockpit, art.cockpitParts, false);
    this.glass = new GlassDisplay(engine.scene(), this.cockpit, art.cube, art.holoOn, art.holoGhost, art.holoJump,
        art.holoBattery);
    this.playerShip = new Entity("player ship");
    engine.scene().add(this.playerShip);
    addParts(engine, this.playerShip, art.playerParts, true);
    this.exhaust = new Exhaust(engine.scene(), this.playerShip);
    art.addLoop(engine.scene(), "ambience", art.playAmbience, 0.7f);
    this.hum = art.addLoop(engine.scene(), "engine hum", art.engineHum, 0f);
    this.danger = art.addLoop(engine.scene(), "danger", art.danger, 0f);
    this.wasCaptured = engine.isMouseCaptured();
    // -Daislopteroids.startPitch=<degrees>: the first ship starts pitched, e.g. upside down (screenshots)
    this.turn.startPitched(Turning.startPitch(System.getProperty(Turning.START_PITCH)));
    this.aim.set(this.turn.orientation);
    afterStep(engine, 0f);
  }

  private static void addParts(Engine engine, Entity parent, java.util.List<Art.Part> parts, boolean shadows) {
    for (var part : parts) {
      final var e = new Entity(parent.name() + " part");
      e.add(new MeshRenderer(part.mesh(), part.material())).castShadows = shadows;
      e.transform().position().set(part.position());
      e.transform().rotation().set(part.rotation());
      e.transform().scale().set(part.scale());
      e.transform().setParent(parent.transform());
      engine.scene().add(e);
    }
  }

  @Override
  public void revealed(Engine engine) {
    this.wasCaptured = engine.isMouseCaptured(); // back from the pause menu: start watching the mouse afresh
  }

  @Override
  public void update(Engine engine, double dtD) {
    final float dt = (float) dtD;
    this.time += dt;
    final var input = engine.input();
    look(engine, dt);
    if (input.wasActionPressed("view")) {
      final var options = this.game.options();
      options.view = options.view.next();
      this.game.saveOptions();
      say(options.view.label.toUpperCase(Locale.ROOT), 1.2f);
    }

    // the engine pushes only ahead, along where the ship points (no sliding, rising or sinking); back brakes
    this.aim.transform(this.forward.set(0f, 0f, -1f));
    float push = input.isActionDown("forward") ? 1f : 0f;
    boolean brake = input.isActionDown("back");
    final var pad = input.firstGamepad();
    if (pad != null) {
      final float y = pad.leftStick(this.stick).y;
      push += Math.max(0f, y);
      brake |= y < -0.5f;
    }
    this.thrust.set(this.forward).mul(Math.min(1f, push));
    boolean fire = input.isActionDown("fire") || (engine.isMouseCaptured()
        && input.isMouseDown(InputState.BUTTON_LEFT));
    boolean jump = input.wasActionPressed("hyperspace");
    if (this.autopilot) {
      this.thrust.set(this.forward).mul(0.3f);
      fire = this.time % 9f < 5f; // in bursts, letting the battery recharge
      jump = this.time > 4f && this.world.ship().hyperspaceCooldown <= 0f; // shows the jump in smoke runs
    }
    final var profiler = engine.profiler();
    profiler.begin("World");
    this.world.step(dt, new Controls(new Vector3f(this.thrust), new Vector3f(this.forward), fire, jump, brake));
    profiler.end();
    afterStep(engine, dt);

    if (!this.world.isGameOver()) {
      final boolean captured = engine.isMouseCaptured();
      if (input.wasActionPressed("pause") || (this.wasCaptured && !captured)) {
        engine.states().push(new PauseState(this.game));
      }
      this.wasCaptured = captured;
    }
  }

  /** Lets the finished game drift on behind the game-over screen. */
  void drift(Engine engine, float dt) {
    this.time += dt;
    this.world.step(dt, Controls.NONE);
    afterStep(engine, dt);
  }

  /** The mouse and stick turn where the player wants to look; the ship turns after it, with inertia. */
  private void look(Engine engine, float dt) {
    final var input = engine.input();
    final var options = this.game.options();
    final var turn = this.turn;
    turn.look(options.yawFor(input.consumeMouseDx()), options.pitchFor(input.consumeMouseDy()));
    final var pad = input.firstGamepad();
    if (pad != null) {
      final var look = pad.rightStick(this.stick);
      turn.look(-look.x * STICK_DEGREES_PER_SECOND * dt,
          (options.invertY ? -look.y : look.y) * STICK_DEGREES_PER_SECOND * dt);
    }
    if (this.autopilot) {
      // in steps, so the steering thrusters show in screenshots
      if ((int) (this.time / 0.8f) != (int) ((this.time - dt) / 0.8f)) {
        turn.look(20f, 0f);
      }
      // nods up and down, 12 degrees either way
      turn.look(0f, 12f * (float) (Math.sin(this.time * 0.7f) - Math.sin((this.time - dt) * 0.7f)));
    }
    turn.step(dt);
    this.aim.set(turn.orientation);
  }

  /** Brings the view up to date with the world and reacts to what happened. */
  private void afterStep(Engine engine, float dt) {
    engine.profiler().begin("World view"); // in the F3 overlay, next to "World"
    final var ship = this.world.ship();
    final var events = this.world.drainEvents();
    final var view = this.camera.transform();
    final var p = view.position();
    final var shown = this.game.options().view;
    if (events.stream().anyMatch(e -> e instanceof GameEvent.ShipDestroyed)) {
      // remember the moment: the camera pulls back from here to watch the ship go
      this.deathAt.set(ship.position);
      this.deathFrom.set(p);
      this.deathView.set(view.rotation());
      this.aim.transform(this.deathBack.set(0f, 0f, 1f));
      this.aim.transform(this.deathUp.set(0f, 1f, 0f));
      this.deathTime = this.time;
    }
    final var shipTurn = this.playerShip.transform();
    if (ship.alive) {
      final var target = new Vector3f(ship.position);
      if (shown.firstPerson()) {
        view.rotation().set(this.aim);
      } else {
        // behind and above the ship, tilted down so the crosshair is where the shots go, CHASE_AIM ahead
        target.add(this.aim.transform(new Vector3f(0f, CHASE_UP, CHASE_BACK)));
        view.rotation().set(this.aim).rotateX((float) -Math.atan2(CHASE_UP, CHASE_BACK + CHASE_AIM));
      }
      final boolean jumped = p.distanceSquared(target) > this.world.arena() * this.world.arena()
          || events.stream().anyMatch(e -> e instanceof GameEvent.Hyperspace || e instanceof GameEvent.ShipRespawned);
      p.set(target);
      shipTurn.position().set(ship.position);
      shipTurn.rotation().set(this.aim);
      if (jumped) {
        view.snapshot(); // flew through a wall, jumped, or the next ship came: no smear across the screen
        shipTurn.snapshot();
      }
      this.deathTime = -1f;
    } else if (this.deathTime >= 0f) {
      final float u = Math.min(1f, (this.time - this.deathTime) / DEATH_PULL);
      final float ease = 1f - (1f - u) * (1f - u) * (1f - u);
      final var away = new Vector3f(this.deathBack).mul(DEATH_BACK).fma(DEATH_UP, this.deathUp).add(this.deathAt);
      this.deathFrom.lerp(away, ease, p);
      final var toWreck = new Vector3f(this.deathAt).sub(p);
      view.rotation().set(this.deathView);
      if (toWreck.lengthSquared() > 1e-4f) {
        view.rotation().slerp(aim(toWreck, this.deathUp), ease);
      }
    }
    this.cockpit.transform().scale().set(ship.alive && shown == View.COCKPIT ? 1f : 0f);
    shipTurn.scale().set(ship.alive && !shown.firstPerson() ? PLAYER_SCALE : 0f);
    this.exhaust.show(this.thrust.dot(this.forward), this.turn.yawSpeed, this.turn.pitchSpeed,
        ship.alive && !shown.firstPerson(), this.game.art().quality, dt);
    final var tuning = this.world.tuning();
    this.glass.show(ship.velocity.length(), tuning.shipMaxSpeed,
        1f - ship.hyperspaceCooldown / Math.max(1e-3f, tuning.hyperspaceCooldown),
        ship.battery / tuning.batteryShots, this.time);
    final var guns = new Vector3f[shown.firstPerson() ? Art.COCKPIT_GUNS.length : Art.PLAYER_GUNS.length];
    for (int i = 0; i < guns.length; i++) {
      guns[i] = shown.firstPerson() ? view.rotation().transform(new Vector3f(Art.COCKPIT_GUNS[i])).add(p)
          : this.aim.transform(new Vector3f(Art.PLAYER_GUNS[i]).mul(PLAYER_SCALE)).add(ship.position);
    }
    this.view.guns(guns);
    this.view.sync(this.world, new Vector3f(p), dt);
    this.view.play(events);
    this.flash = Math.max(0f, this.flash - dt * 1.5f);
    this.warpFlash = Math.max(0f, this.warpFlash - dt * 2f);
    followAmbience(dt);
    warn(engine);
    String rammedFor = null; // the points for an enemy ship the ship flew into, this step
    for (GameEvent e : events) {
      switch (e) {
      case GameEvent.WaveStarted w -> say("WAVE " + w.wave(), 2.5f);
      case GameEvent.BossAppeared b -> say(b.kind() == Boss.Kind.SCOUT ? "SCOUT!" : "ENEMY SHIP!", 2.5f);
      case GameEvent.BossDestroyed b -> {
        rammedFor = (b.kind() == Boss.Kind.SCOUT ? "SCOUT" : "ENEMY SHIP") + " DESTROYED  +" + b.points();
        say(rammedFor, 2.5f);
      }
      case GameEvent.BossLeaving b -> say(leaving(b.kind()), 2f);
      case GameEvent.BossLeft b -> say(left(b.kind()), 2f);
      case GameEvent.ExtraLife l -> say("EXTRA SHIP!", 2.5f);
      case GameEvent.Hyperspace h -> this.warpFlash = 1f;
      case GameEvent.ShipDestroyed s -> {
        this.flash = 0.5f; // less than before: now the explosion is there to see
        this.lostTo = s.cause();
        if (this.world.lives() > 0) {
          // until the next ship appears; the points for a ram stay with it
          final boolean rammed = s.cause() == GameEvent.Cause.ENEMY_SHIP || s.cause() == GameEvent.Cause.SCOUT;
          if (rammed && rammedFor != null) {
            this.messages.lost(shipLost(s.cause()), rammedFor);
            this.messages.clearNews();
          } else {
            this.messages.lost(shipLost(s.cause()));
          }
        }
      }
      case GameEvent.ShipRespawned r -> {
        this.messages.respawned();
        final var news = respawnNews(this.world.lives());
        if (news != null) {
          say(news, 2.5f);
        }
      }
      case GameEvent.ShieldDown d -> this.shieldDownAt = this.time;
      case GameEvent.GameOver g -> engine.states().push(new GameOverState(this.game, this, g.score(),
          this.world.wave(), this.difficulty, this.custom, this.lostTo));
      default -> {
      }
      }
    }
    engine.profiler().end();
  }

  /**
   * The engine hums only while it pushes (W, the stick), louder and higher the harder; drifting is silent. The throb
   * swells while an enemy ship is about.
   */
  private void followAmbience(float dt) {
    final var ship = this.world.ship();
    final float push = ship.alive && !this.world.isGameOver() ? Math.min(1f, this.thrust.dot(this.forward)) : 0f;
    final float humTarget = push > 0f ? 0.12f + 0.4f * push : 0f;
    this.hum.volume = approach(this.hum.volume, humTarget, dt * 4f); // quick to start and to die away
    this.hum.pitch = 0.8f + 0.5f * push;
    final float dangerTarget = this.world.boss() != null && !this.world.isGameOver() ? 0.6f : 0f;
    this.danger.volume = approach(this.danger.volume, dangerTarget, dt * 0.5f);
  }

  private static float approach(float value, float target, float step) {
    return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
  }

  /**
   * Looks for rocks and enemy shots about to hit the ship ({@code ship.warningTime} ahead), and beeps when a new one
   * shows up. What the ship's shield will absorb is none (see {@link World#threats}); no warning at all when the player
   * turned it off.
   */
  private void warn(Engine engine) {
    final float ahead = this.world.tuning().shipWarningTime;
    final boolean on = this.game.options().threatWarning.beeps();
    this.threats = on ? this.world.threats(ahead) : List.of();
    if (this.warning.update(this.threats, this.time)) {
      this.beeps++;
      engine.audio().play2D(this.game.art().warning, 0.6f, AudioBus.EFFECTS);
    }
  }

  /** The threats to mark on screen and on the radar: none if the player chose to be warned by the beep only. */
  private List<Threat> markedThreats() {
    return this.game.options().threatWarning.markers() ? this.threats : List.of();
  }

  /**
   * The ship's own displays: the radar and, above it, markers for the enemy ship, the last rocks and what is about to
   * hit. While the ship is gone the view is the pulled-back camera's, so they are not drawn. The markers are placed as
   * seen from the camera ({@code eye}, behind the ship in the view from behind it), the radar is the ship's.
   */
  private void shipHud(UiCanvas ui, int width, int height, Vector3f shipAt, Vector3f eye) {
    final var view = this.camera.transform().rotation();
    final float fov = this.camera.get(Camera.class).fovDegrees;
    final var threats = markedThreats();
    // first: its see-through backdrop would darken a marker below it to look like a copy fading out far away
    if (this.game.options().radar) {
      Radar.draw(ui, width, height, this.world, shipAt, view, threats);
    }
    final var rocks = this.world.asteroids();
    if (rocks.size() < MARK_ROCKS_BELOW) {
      final var toRock = new Vector3f();
      for (var rock : rocks) {
        if (isThreat(threats, rock)) {
          continue; // its red threat marker below says more
        }
        this.world.delta(eye, rock.position, toRock);
        mark(ui, width, height, toRock, eye, 2f * rock.radius(), view, fov, Markers.Kind.ROCK, rock, "ROCK", 0,
            ROCK_GREY);
      }
    }
    final var boss = this.world.boss();
    if (boss != null) {
      final var toBoss = this.world.delta(eye, boss.position, new Vector3f());
      final boolean scout = boss.kind == Boss.Kind.SCOUT;
      final var name = scout ? "SCOUT" : "ENEMY";
      final int pips = hitsShown(boss.health, boss.startHealth);
      mark(ui, width, height, toBoss, eye, boss.kind.radius * 1.5f, view, fov, Markers.Kind.ENEMY, boss, name, pips,
          scout ? SCOUT_AMBER : ENEMY_RED);
    }
    // what is about to hit: a red bracket on screen, else a red arrow at the edge pointing its way
    for (var threat : threats) {
      final var to = new Vector3f(shipAt).add(threat.offset()).sub(eye);
      final var label = String.format(Locale.ROOT, "%s %.1f s", threat.isShot() ? "SHOT" : "ROCK", threat.seconds());
      final var tag = new Markers.Tag(threat.source(), Markers.Kind.THREAT, threat.seconds(), label, 0, Radar.THREAT,
          1f);
      if (!this.markers.brackets(ui, width, height, to, view, fov, tag)) {
        this.markers.arrow(ui, width, height, to, view, tag);
      }
    }
    this.markers.draw(ui, this.time);
  }

  private static boolean isThreat(List<Threat> threats, Object source) {
    for (var threat : threats) {
      if (threat.source() == source) {
        return true;
      }
    }
    return false;
  }

  /**
   * Marks something {@code toNearest} away (the way to its nearest copy): brackets around every copy of it on screen,
   * beyond the arena's walls too (fainter as they fade out with the distance); and, only if none is on screen, an arrow
   * at the edge of the screen pointing to the nearest one. {@code pips}: how many pips follow the label (0 for none).
   */
  private void mark(UiCanvas ui, int width, int height, Vector3f toNearest, Vector3f eye, float reach,
      Quaternionf view, float fov, Markers.Kind kind, Object source, String name, int pips, float[] color) {
    final float arena = this.world.arena();
    final int n = WorldView.images(new Vector3f(eye).add(toNearest), eye, arena, reach, this.copies);
    final float start = WorldView.fadeStart(arena);
    final float end = WorldView.viewRadius(arena);
    final var to = new Vector3f();
    boolean seen = false;
    for (int i = 0; i < n; i++) {
      this.copies.get(i).sub(eye, to);
      final float d = to.length();
      final float t = Math.max(0f, Math.min(1f, (d - start) / (end - start)));
      final float alpha = 1f - t * t * (3f - 2f * t); // as the copy itself fades (shaders/far.frag)
      if (alpha > 0.05f && this.markers.brackets(ui, width, height, to, view, fov,
          new Markers.Tag(source, kind, 0f, label(name, d), pips, color, alpha))) {
        seen = true;
      }
    }
    if (!seen) {
      this.markers.arrow(ui, width, height, toNearest, view,
          new Markers.Tag(source, kind, 0f, label(name, toNearest.length()), pips, color, 1f));
    }
  }

  /**
   * How many pips the enemy's marker shows: one per hit it still takes ({@code health}), down to one at its last hit;
   * none for an enemy that one hit destroyed from the start ({@code startHealth} 1: a scout, or {@code enemy.health = 1}
   * by tuning), as there is nothing to count down.
   */
  static int hitsShown(int health, int startHealth) {
    return startHealth > 1 ? Math.max(0, health) : 0;
  }

  private static String label(String name, float distance) {
    return String.format(Locale.ROOT, "%s %.0f m", name, distance);
  }

  /** Where the copies of something being marked are (reused). */
  private final List<Vector3f> copies = new ArrayList<>();

  /** The rotation of a camera that looks along {@code direction}, with {@code up} upwards on the screen. */
  static Quaternionf aim(Vector3f direction, Vector3f up) {
    // the view rotation turns the direction to -z; the camera's own rotation is its inverse
    return new Quaternionf().lookAlong(new Vector3f(direction).normalize(), up).conjugate();
  }

  /** The news that an enemy ship of this kind is about to leave. */
  static String leaving(Boss.Kind kind) {
    return (kind == Boss.Kind.SCOUT ? "SCOUT" : "ENEMY SHIP") + " LEAVING";
  }

  /** The news that an enemy ship of this kind left. */
  static String left(Boss.Kind kind) {
    return kind == Boss.Kind.SCOUT ? "THE SCOUT LEFT" : "THE ENEMY SHIP LEFT";
  }

  /** The message while the next ship comes, e.g. "SHIP LOST: HIT BY A ROCK". */
  static String shipLost(GameEvent.Cause cause) {
    return "SHIP LOST: " + cause.text.toUpperCase(java.util.Locale.ROOT);
  }

  /**
   * What the HUD says under the crosshair about the shield, or null for nothing: the whole seconds left, rounded up,
   * while it is on ({@code left} seconds), and "SHIELD DOWN" for {@link #SHIELD_DOWN_SHOWN} seconds after it ran out
   * ({@code sinceDown} seconds ago).
   */
  static String shieldLabel(boolean alive, float left, float sinceDown) {
    if (!alive) {
      return null;
    }
    if (left > 0f) {
      return "SHIELD " + (int) Math.ceil(left);
    }
    return sinceDown >= 0f && sinceDown < SHIELD_DOWN_SHOWN ? "SHIELD DOWN" : null;
  }

  /**
   * The next-wave label next to the wave number: {@code NEXT WAVE HELD (count/limit)} while the wave waits for a
   * crowded arena to thin out, {@code NEXT WAVE WITH YOUR SHIP} while it waits only for the next ship, else the
   * countdown in whole seconds rounded up; null if there is no countdown.
   */
  static String nextWaveLabel(boolean held, boolean withShip, int count, int limit, float nextWave) {
    if (held) {
      return "NEXT WAVE HELD (" + count + "/" + limit + ")";
    }
    if (withShip) {
      return "NEXT WAVE WITH YOUR SHIP";
    }
    if (!Float.isFinite(nextWave)) {
      return null;
    }
    return "NEXT WAVE " + (int) Math.ceil(Math.max(0f, nextWave));
  }

  /** Whether the next-wave label is steady amber (the wave waits) rather than the countdown's colours. */
  static boolean nextWaveSteady(boolean held, boolean withShip) {
    return held || withShip;
  }

  /** Whether the shield countdown blinks: only in its last second, steady before. */
  static boolean shieldBlinks(float left) {
    return left > 0f && left <= 1f;
  }

  /** The shield label's colour (r, g, b): the HUD's warning amber for "SHIELD DOWN", soft green for the countdown. */
  static float[] shieldColor(String label) {
    return "SHIELD DOWN".equals(label) ? new float[] {1f, 0.75f, 0.3f} : new float[] {0.6f, 1f, 0.8f};
  }

  /** The news when a new ship appears with {@code lives} ships left (this one counted): "LAST SHIP", else null. */
  static String respawnNews(int lives) {
    return lives == 1 ? "LAST SHIP" : null;
  }

  /** The colour of the {@code SHIPS} readout: warning amber while the ship flown is the last one, else soft green. */
  static float[] livesColor(int lives) {
    return lives == 1 ? new float[] {1f, 0.75f, 0.3f} : new float[] {0.6f, 1f, 0.8f};
  }

  private void say(String text, float seconds) {
    this.messages.say(text, seconds, this.time);
  }

  @Override
  public void draw(Engine engine, UiCanvas ui, int width, int height) {
    Hud.screen(width, height);
    if (this.flash > 0f) {
      ui.drawRect(0f, 0f, width, height, 0.8f, 0.1f, 0.05f, this.flash * 0.45f);
    }
    if (this.warpFlash > 0f) {
      ui.drawRect(0f, 0f, width, height, 0.75f, 0.85f, 1f, this.warpFlash * this.warpFlash * 0.8f);
    }
    if (this.world.isGameOver()) {
      return; // the game-over screen takes over
    }
    final var ship = this.world.ship();
    if (ship.alive) {
      Hud.crosshair(ui, width, height);
    }
    Hud.text(ui, String.format(Locale.ROOT, "SCORE  %d", this.world.score()), 16f, 14f, 1.6f, 1f, 1f, 1f, 1f);
    final var waveLine = "WAVE " + this.world.wave() + "    ROCKS " + this.world.asteroids().size() + "    "
        + this.difficulty.label.toUpperCase(Locale.ROOT);
    final float waveY = 14f + Hud.lineHeight(ui, 1.6f) + 2f;
    Hud.text(ui, waveLine, 16f, waveY, 1.1f, 0.75f, 0.8f, 0.9f, 1f);
    final var next = nextWaveLabel(this.world.waveHeld(), this.world.waveWaitsForShip(), this.world.crowdCount(),
        this.world.tuning().crowdLimit, this.world.nextWaveIn());
    if (next != null) {
      final float nextX = 16f + Hud.width(ui, waveLine, 1.1f) + 30f;
      if (nextWaveSteady(this.world.waveHeld(), this.world.waveWaitsForShip())) {
        // the wave waits (crowded arena, or the next ship): steady amber, no blinking for minutes
        Hud.text(ui, next, nextX, waveY, 1.1f, 1f, 0.75f, 0.3f, 1f);
      } else {
        // the wave timer: amber, then blinking, as the next wave closes in
        final int seconds = (int) Math.ceil(Math.max(0f, this.world.nextWaveIn()));
        if (seconds <= 5) {
          final float a = seconds <= 3 && (int) (this.time * 6) % 2 != 0 ? 0.45f : 1f;
          Hud.text(ui, next, nextX, waveY, 1.1f, 1f, 0.75f, 0.3f, a);
        } else {
          Hud.text(ui, next, nextX, waveY, 1.1f, 0.75f, 0.8f, 0.9f, 1f);
        }
      }
    }
    final int ships = Math.max(0, this.world.lives());
    final var lives = "SHIPS " + (ships > 6 ? "▲ x" + ships : "▲ ".repeat(ships).trim());
    final float[] livesColor = livesColor(ships);
    Hud.text(ui, lives, width - Hud.width(ui, lives, 1.6f) - 16f, 14f, 1.6f, livesColor[0], livesColor[1], livesColor[2],
        1f);
    final var shield = shieldLabel(ship.alive, ship.invulnerable, this.time - this.shieldDownAt);
    if (shield != null && (!shieldBlinks(ship.invulnerable) || (int) (this.time * 6) % 2 == 0)) {
      final float[] c = shieldColor(shield);
      Hud.centered(ui, shield, width, Hud.belowCrosshair(height), 1.1f, c[0], c[1], c[2], 0.9f);
    }
    if (this.custom) {
      Hud.text(ui, "CUSTOM TUNING", 16f, 14f + Hud.lineHeight(ui, 1.6f) + Hud.lineHeight(ui, 1.1f) + 6f, 1f, 1f, 0.75f, 0.3f, 1f);
    }
    shipReadouts(ui, height, ship, this.game.options().view, this.world.tuning().batteryShots, this.time);

    // the cause of a lost ship stays until the next one; news goes on its own line below it
    final var idle = this.world.waitingForSpace() ? "WAITING FOR A CLEAR SPACE" : null;
    final var lines = this.messages.lines(this.time, ship.alive, idle);
    final float messagesY = height * 0.28f;
    if (ship.alive) {
      // the markers' labels keep clear of what is said in the middle (of the shield's line while it blinks, too)
      if (shield != null) {
        keepClear(ui, shield, width, Hud.belowCrosshair(height), 1.1f);
      }
      float y = messagesY;
      for (var line : lines) {
        keepClear(ui, line.text(), width, y, 2.2f);
        y += Hud.lineHeight(ui, 2.2f) + 4f;
      }
      shipHud(ui, width, height, ship.position, this.camera.transform().position());
    }
    float y = messagesY;
    for (var line : lines) {
      Hud.centered(ui, line.text(), width, y, 2.2f, 1f, 0.9f, 0.5f, line.alpha());
      y += Hud.lineHeight(ui, 2.2f) + 4f;
    }
  }

  /** Keeps the markers' labels clear of a line of text centred at {@code y}. */
  private void keepClear(UiCanvas ui, String text, int width, float y, float scale) {
    final float w = Hud.width(ui, text, scale);
    this.markers.keepClear((width - w) / 2f, y, w, Hud.lineHeight(ui, scale));
  }

  /**
   * The ship's readouts at the bottom left: speed, hyperspace and the laser's battery. Only while there is a ship, and
   * not in the cockpit, where speed and hyperspace are on its glass ({@link GlassDisplay}).
   */
  static void shipReadouts(UiCanvas ui, int height, Ship ship, View view, float batteryShots, float time) {
    if (!ship.alive || view == View.COCKPIT) {
      return;
    }
    final float cooldown = ship.hyperspaceCooldown;
    final var speed = String.format(Locale.ROOT, "SPEED %2.0f", ship.velocity.length());
    final float bottom = height - Hud.lineHeight(ui, 1.1f) - 14f;
    Hud.text(ui, speed, 16f, bottom, 1.1f, 0.75f, 0.8f, 0.9f, 1f);
    final var jump = cooldown > 0f ? String.format(Locale.ROOT, "JUMP %.0f", Math.ceil(cooldown)) : "JUMP READY  (E)";
    final float jumpX = 16f + Hud.width(ui, "SPEED 00", 1.1f) + 30f;
    if (cooldown > 0f) {
      Hud.text(ui, jump, jumpX, bottom, 1.1f, 0.6f, 0.62f, 0.7f, 1f);
    } else {
      Hud.text(ui, jump, jumpX, bottom, 1.1f, 0.6f, 0.85f, 1f, 1f);
    }
    // the gun's battery: a bar of blocks over a faint full-length one, so it keeps its length; red and blinking once
    // it is flat
    final float charge = ship.battery / batteryShots;
    final int blocks = Math.round(10 * charge);
    final float laserX = jumpX + Hud.width(ui, "JUMP READY  (E)", 1.1f) + 30f;
    final float barX = laserX + Hud.width(ui, "LASER ", 1.1f);
    final boolean flat = ship.battery < 1f;
    final boolean low = charge < 0.25f;
    final float r = flat || low ? 1f : 0.6f;
    final float g = flat ? 0.3f : low ? 0.7f : 0.85f;
    final float b = flat ? 0.25f : low ? 0.3f : 1f;
    final float a = flat && (int) (time * 6) % 2 != 0 ? 0.4f : 1f;
    Hud.text(ui, "LASER", laserX, bottom, 1.1f, r, g, b, a);
    Hud.text(ui, "█".repeat(10), barX, bottom, 1.1f, r, g, b, 0.2f);
    if (blocks > 0) {
      Hud.text(ui, "█".repeat(blocks), barX, bottom, 1.1f, r, g, b, a);
    }
  }
}
