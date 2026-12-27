package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import aislopteroids.model.Asteroid;
import aislopteroids.model.World;
import engine.core.Engine;
import engine.core.EngineConfig;
import engine.debug.DebugOverlayPlugin;
import engine.input.MouseReleasePlugin;

/**
 * The whole game on the engine without a window: title screen, a game flying itself, the plugins it chose. Faster than
 * real time, so a minute of play takes a few seconds; the smoke run in CI still checks what is drawn.
 */
class HeadlessGameTest {
  private static final int STEPS_PER_SECOND = 60;

  @TempDir
  Path userDir;
  private Engine engine;

  @BeforeEach
  void ownUserDirectory() {
    System.setProperty("engine.userDir", this.userDir.toString());
  }

  @AfterEach
  void stop() {
    if (this.engine != null) {
      this.engine.stop();
    }
    System.clearProperty("engine.userDir");
    System.clearProperty("aislopteroids.autopilot");
    System.clearProperty(Turning.START_PITCH);
  }

  private Engine start() {
    this.engine = new Engine(EngineConfig.load("application.properties"), new AISlopTeroidsGame());
    this.engine.startHeadless();
    return this.engine;
  }

  @Test
  void onlyTheEnginePluginsTheGameUses() {
    final var e = start();
    assertTrue(e.plugin(MouseReleasePlugin.class).isPresent());
    final var debug = e.plugin(DebugOverlayPlugin.class);
    assertTrue(debug.isPresent());
    assertFalse(debug.get().isVisible(), "the debug text would cover the HUD");
    assertFalse(e.hasPlugin("engine.first-person-input"), "the game binds its own controls");
    assertFalse(e.hasPlugin("engine.impact-sounds"), "the game has no rigid bodies to sound");
    assertTrue(e.input().actions().contains("forward") && e.input().actions().contains("back"));
  }

  @Test
  void theTitleScreenRuns() {
    final var e = start();
    e.runTicks(10 * STEPS_PER_SECOND);
    assertInstanceOf(TitleState.class, e.states().current());
  }

  @Test
  void aGameThatFliesItselfRunsForAMinute() {
    System.setProperty("aislopteroids.autopilot", "true");
    final var e = start();
    e.runTicks(60 * STEPS_PER_SECOND);
    final var state = e.states().current();
    assertTrue(state instanceof PlayState || state instanceof GameOverState, "still playing, or game over: " + state);
  }

  @Test
  void everyRockDrawnIsARockInTheGame() throws ReflectiveOperationException {
    System.setProperty("aislopteroids.autopilot", "true");
    final var e = start();
    e.runTicks(STEPS_PER_SECOND);
    for (int second = 0; second < 40 && e.states().current() instanceof PlayState; second++) {
      e.runTicks(STEPS_PER_SECOND);
      final var play = (PlayState) e.states().current();
      final var world = (World) field(play, "world");
      final var view = field(play, "view");
      final var viewer = (Vector3f) field(view, "viewer");
      final float arena = world.arena();
      final List<Vector3f> images = new ArrayList<>();
      final List<Vector3f> drawn = new ArrayList<>();
      for (var a : world.asteroids()) {
        final var near = World.delta(viewer, a.position, new Vector3f(), arena).add(viewer);
        final int n = WorldView.images(near, viewer, arena, 2f * a.radius(), images);
        for (int i = 0; i < n; i++) {
          drawn.add(new Vector3f(images.get(i)));
        }
      }
      final var scene = e.scene();
      for (var entity : scene.entities()) {
        if (entity.name().endsWith(" rock") && scene.contains(entity)) {
          final var p = entity.transform().position();
          assertTrue(drawn.stream().anyMatch(d -> d.distance(p) < 1e-3f),
              "a " + entity.name() + " at " + p + " that is no rock of the game (second " + second + ")");
        }
      }
    }
  }

  @Test
  void aRockAboutToHitIsNotWarnedOfWithLotsOfShieldLeft() throws ReflectiveOperationException {
    System.setProperty("aislopteroids.autopilot", "true");
    final var e = start();
    e.runTicks(STEPS_PER_SECOND / 2);
    final var play = (PlayState) e.states().current();
    final var world = (World) field(play, "world");
    final var ship = world.ship();
    assertTrue(ship.invulnerable > 0f, "a new ship is shielded");
    world.clearAsteroids();
    // from behind, where the autopilot does not shoot
    final var toward = new Vector3f(ship.velocity).add(0f, 0f, -15f);
    world.addAsteroid(Asteroid.Size.BIG, new Vector3f(ship.position).add(0f, 0f, 20f), toward);
    e.runTicks(2);
    assertTrue(((List<?>) field(play, "threats")).isEmpty(), "no warning: the shield absorbs it");
    ship.invulnerable = 0f;
    e.runTicks(2);
    assertFalse(((List<?>) field(play, "threats")).isEmpty(), "the rock on its way is warned of");
  }

  @Test
  void aRockArrivingJustAfterTheShieldIsWarnedOfBeforeItIsDown() throws ReflectiveOperationException {
    System.setProperty("aislopteroids.autopilot", "true");
    final var e = start();
    e.runTicks(STEPS_PER_SECOND / 2);
    final var play = (PlayState) e.states().current();
    final var options = ((AISlopTeroidsGame) field(play, "game")).options();
    final var world = (World) field(play, "world");
    final var ship = world.ship();
    world.clearAsteroids();
    ship.invulnerable = 1f;
    final int before = (int) field(play, "beeps");
    // from behind, where the autopilot does not shoot: there in 1.2 s
    final float way = World.BIG_RADIUS + World.SHIP_RADIUS + 1.2f * 15f;
    world.addAsteroid(Asteroid.Size.BIG, new Vector3f(ship.position).add(0f, 0f, way),
        new Vector3f(ship.velocity).add(0f, 0f, -15f));

    options.threatWarning = ThreatWarning.Mode.OFF;
    e.runTicks(1);
    assertTrue(((List<?>) field(play, "threats")).isEmpty(), "off: no warning");
    assertEquals(before, (int) field(play, "beeps"), "off: no beep");

    options.threatWarning = ThreatWarning.Mode.SOUND_ONLY;
    e.runTicks(1);
    assertEquals(before + 1, (int) field(play, "beeps"), "beeped for");
    assertTrue(((List<?>) call(play, "markedThreats")).isEmpty(), "but not marked");

    options.threatWarning = ThreatWarning.Mode.MARKERS_AND_SOUND;
    e.runTicks(1);
    assertEquals(1, ((List<?>) call(play, "markedThreats")).size(), "marked");
    assertTrue(ship.alive && ship.invulnerable > 0.9f, "all that with the shield still on: " + ship.invulnerable);
  }

  @Test
  void theShieldGoingDownIsMarkedInTheGame() throws ReflectiveOperationException {
    System.setProperty("aislopteroids.autopilot", "true");
    final var e = start();
    e.runTicks(STEPS_PER_SECOND / 2);
    final var play = (PlayState) e.states().current();
    final var world = (World) field(play, "world");
    world.clearAsteroids(); // nothing to lose the ship to before its shield is down
    assertEquals(Float.NEGATIVE_INFINITY, (float) field(play, "shieldDownAt"), "still shielded");
    e.runTicks((int) (world.tuning().shieldTime * STEPS_PER_SECOND));
    assertTrue(world.ship().alive && world.ship().canBeHit());
    final float at = (float) field(play, "shieldDownAt");
    assertTrue(Float.isFinite(at) && at > 0f, "the moment the shield went down: " + at);
  }

  @Test
  void soundOnlyBeepsButMarksNothingAndOffDoesNeither() throws ReflectiveOperationException {
    System.setProperty("aislopteroids.autopilot", "true");
    final var e = start();
    e.runTicks(STEPS_PER_SECOND / 2);
    final var play = (PlayState) e.states().current();
    final var options = ((AISlopTeroidsGame) field(play, "game")).options();
    final var world = (World) field(play, "world");
    final var ship = world.ship();
    ship.invulnerable = 0f;
    world.clearAsteroids();

    options.threatWarning = ThreatWarning.Mode.SOUND_ONLY;
    final int before = (int) field(play, "beeps");
    world.addAsteroid(Asteroid.Size.BIG, new Vector3f(ship.position).add(0f, 0f, 20f),
        new Vector3f(ship.velocity).add(0f, 0f, -15f));
    e.runTicks(2);
    assertFalse(((List<?>) field(play, "threats")).isEmpty(), "the rock on its way is still found");
    assertTrue((int) field(play, "beeps") > before, "and beeped for");
    assertTrue(((List<?>) call(play, "markedThreats")).isEmpty(), "but not marked");
    assertFalse((boolean) field(play, "custom"), "a display choice, not tuning: best scores count");

    options.threatWarning = ThreatWarning.Mode.MARKERS_AND_SOUND;
    e.runTicks(1);
    assertFalse(((List<?>) call(play, "markedThreats")).isEmpty(), "marked again with the markers on");

    options.threatWarning = ThreatWarning.Mode.OFF;
    world.clearAsteroids();
    e.runTicks(STEPS_PER_SECOND * 2); // past the gap between beeps
    final int quiet = (int) field(play, "beeps");
    world.addAsteroid(Asteroid.Size.BIG, new Vector3f(ship.position).add(0f, 0f, 20f),
        new Vector3f(ship.velocity).add(0f, 0f, -15f));
    e.runTicks(2);
    assertTrue(((List<?>) field(play, "threats")).isEmpty(), "off: no warning");
    assertTrue(((List<?>) call(play, "markedThreats")).isEmpty(), "off: no marker");
    assertTrue((int) field(play, "beeps") == quiet, "off: no beep");
  }

  private static Object call(Object o, String name) throws ReflectiveOperationException {
    final var m = o.getClass().getDeclaredMethod(name);
    m.setAccessible(true);
    return m.invoke(o);
  }

  @Test
  void aStartPitchStartsTheFirstShipUpsideDownAndItFiresThatWay() throws ReflectiveOperationException {
    System.setProperty("aislopteroids.autopilot", "true");
    System.setProperty(Turning.START_PITCH, "180");
    final var e = start();
    e.runTicks(STEPS_PER_SECOND / 4); // before the autopilot's first turn
    final var play = (PlayState) e.states().current();
    final var camera = (engine.ecs.Entity) field(play, "camera");
    final var rotation = camera.transform().rotation();
    final var up = rotation.transform(new Vector3f(0f, 1f, 0f));
    final var ahead = rotation.transform(new Vector3f(0f, 0f, -1f));
    assertTrue(up.y < -0.9f, "the camera is upside down: " + up);
    assertTrue(ahead.z > 0.9f, "and looks back over the top: " + ahead);
    final var world = (World) field(play, "world");
    assertFalse(world.bullets().isEmpty(), "the autopilot fires from the start");
    for (var b : world.bullets()) {
      assertTrue(new Vector3f(b.velocity).sub(world.ship().velocity).normalize().dot(ahead) > 0.9f,
          "shots go where the upside-down ship points: " + b.velocity);
    }
  }

  @Test
  void withoutAStartPitchTheShipStartsLevel() throws ReflectiveOperationException {
    System.setProperty("aislopteroids.autopilot", "true");
    System.setProperty(Turning.START_PITCH, "not a number");
    final var e = start();
    e.runTicks(STEPS_PER_SECOND / 4);
    final var play = (PlayState) e.states().current();
    final var camera = (engine.ecs.Entity) field(play, "camera");
    assertTrue(camera.transform().rotation().transform(new Vector3f(0f, 1f, 0f)).y > 0.9f, "level, as without it");
  }

  private static Object field(Object o, String name) throws ReflectiveOperationException {
    final var f = o.getClass().getDeclaredField(name);
    f.setAccessible(true);
    return f.get(o);
  }
}
