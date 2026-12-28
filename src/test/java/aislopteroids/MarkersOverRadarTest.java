package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import aislopteroids.model.Asteroid;
import aislopteroids.model.Boss;
import aislopteroids.model.Bullet;
import aislopteroids.model.Threat;
import aislopteroids.model.World;
import engine.core.Engine;
import engine.core.EngineConfig;
import engine.ecs.Entity;
import engine.render.UiCanvas;
import engine.render.UiFont;

/**
 * The radar's dark, see-through backdrop is drawn below every marker: above them it would darken a near threat until it
 * looks like a copy fading out far away.
 */
class MarkersOverRadarTest {
  private static final int WIDTH = 1280;
  private static final int HEIGHT = 720;
  private static final Vector3f AHEAD = new Vector3f(0f, 0f, -1f);
  private static final Vector3f ABOVE = new Vector3f(0f, 1f, 0f);
  private static final Vector3f BEHIND = new Vector3f(0f, 0f, 1f);

  /** One thing drawn, with its place, size and colour; {@code text} is null for a rectangle. */
  private record Op(String text, float x, float y, float w, float h, float r, float g, float b, float a) {
  }

  /** Keeps everything drawn, in order, measuring every character as 8 px wide and a line as 16 px. */
  private static final class Recording implements UiCanvas {
    final List<Op> ops = new ArrayList<>();

    @Override
    public void drawRect(float x, float y, float w, float h, float r, float g, float b, float a) {
      this.ops.add(new Op(null, x, y, w, h, r, g, b, a));
    }

    @Override
    public void drawText(UiFont font, String text, float x, float y, float scale, float r, float g, float b, float a) {
      this.ops.add(new Op(text, x, y, textWidth(font, text, scale), lineHeight(font, scale), r, g, b, a));
    }

    @Override
    public float textWidth(UiFont font, String text, float scale) {
      return text.length() * 8f * scale;
    }

    @Override
    public float lineHeight(UiFont font, float scale) {
      return 16f * scale;
    }
  }

  @TempDir
  Path userDir;
  private Engine engine;
  private PlayState play;
  private World world;
  private Options options;

  @BeforeEach
  void startAGameWithNothingAround() throws ReflectiveOperationException {
    System.setProperty("engine.userDir", this.userDir.toString());
    System.setProperty("aislopteroids.autopilot", "true");
    this.engine = new Engine(EngineConfig.load("application.properties"), new AISlopTeroidsGame());
    this.engine.startHeadless();
    this.engine.runTicks(30);
    this.play = assertInstanceOf(PlayState.class, this.engine.states().current());
    this.world = (World) field(PlayState.class, "world").get(this.play);
    this.options = ((AISlopTeroidsGame) field(PlayState.class, "game").get(this.play)).options();
    this.options.view = View.COCKPIT; // the camera is where the ship is
    this.engine.runTicks(1);
    this.world.clearAsteroids();
    bullets().clear();
    this.world.ship().invulnerable = 0f;
  }

  @AfterEach
  void stop() {
    if (this.engine != null) {
      this.engine.stop();
    }
    System.clearProperty("engine.userDir");
    System.clearProperty("aislopteroids.autopilot");
  }

  @Test
  void enemyShipsAreMarkedOverTheRadar() throws ReflectiveOperationException {
    for (var kind : Boss.Kind.values()) {
      final var name = kind == Boss.Kind.SCOUT ? "SCOUT " : "ENEMY ";
      final var boss = this.world.summon(kind);
      boss.position.set(at(AHEAD, 60f));
      assertBrackets(markersOverRadar(), name);
      boss.position.set(at(ABOVE, 60f));
      assertArrow(markersOverRadar(), name);
    }
  }

  @Test
  void aFadingCopyBeyondTheWallsIsMarkedOverTheRadarAndStillFades() throws ReflectiveOperationException {
    final var boss = this.world.summon(Boss.Kind.BIG);
    camera().identity(); // looks along the arena's walls, so the copy beyond one is straight ahead, 230 m away
    boss.position.set(at(BEHIND, 2f * this.world.arena() - 230f));
    final var label = assertBrackets(markersOverRadar(), "ENEMY 230 m");
    assertTrue(label.a() > 0.05f && label.a() < 0.95f, "fades with the distance: " + label.a());
  }

  @Test
  void theLastRocksAreMarkedOverTheRadar() throws ReflectiveOperationException {
    this.world.addAsteroid(Asteroid.Size.BIG, at(AHEAD, 60f), new Vector3f());
    assertBrackets(markersOverRadar(), "ROCK 60 m");
    this.world.clearAsteroids();
    this.world.addAsteroid(Asteroid.Size.BIG, at(ABOVE, 60f), new Vector3f());
    assertArrow(markersOverRadar(), "ROCK 60 m");
  }

  @Test
  void threatsAreMarkedOverTheRadar() throws ReflectiveOperationException {
    for (var direction : List.of(AHEAD, ABOVE)) {
      this.world.clearAsteroids();
      bullets().clear();
      final var from = at(direction, 20f);
      final var toward = new Vector3f(this.world.ship().position).sub(from).add(this.world.ship().velocity);
      this.world.addAsteroid(Asteroid.Size.BIG, from, toward);
      assertThreat(direction, "ROCK ");

      this.world.clearAsteroids();
      final var shot = new Bullet(Boss.Kind.BIG);
      shot.position.set(from);
      shot.velocity.set(toward);
      shot.timeLeft = 5f;
      bullets().add(shot);
      assertThreat(direction, "SHOT ");
    }
  }

  @Test
  void aMarkersLabelKeepsClearOfTheMessagesInTheMiddle() throws ReflectiveOperationException {
    final var messages = (HudMessages) field(PlayState.class, "messages").get(this.play);
    final var direction = new Vector3f(0f, 0.36f, -1f).normalize(); // its label goes where the message is
    this.world.addAsteroid(Asteroid.Size.BIG, at(direction, 100f), new Vector3f());
    messages.clearNews();
    final var alone = label(draw(), "ROCK 100 m");
    messages.say("ENEMY SHIP LEAVING", 100f, 0f);
    var ops = draw();
    final var message = label(ops, "ENEMY SHIP LEAVING");
    assertTrue(overlap(alone, message), "the usual place is taken");
    assertFalse(overlap(label(ops, "ROCK 100 m"), message), "clear of the message");

    // the same with the shield's line under the crosshair
    this.world.clearAsteroids();
    messages.clearNews();
    this.world.addAsteroid(Asteroid.Size.BIG, at(AHEAD, 100f), new Vector3f());
    final var usual = label(draw(), "ROCK 100 m");
    this.world.ship().invulnerable = 3f;
    ops = draw();
    final var shield = label(ops, "SHIELD 3");
    assertTrue(overlap(usual, shield), "the usual place is taken");
    assertFalse(overlap(label(ops, "ROCK 100 m"), shield), "clear of the shield's line");
  }

  private List<Op> draw() {
    final var ui = new Recording();
    this.play.draw(this.engine, ui, WIDTH, HEIGHT);
    return ui.ops;
  }

  private static boolean overlap(Op a, Op b) {
    return a.x() < b.x() + b.w() && b.x() < a.x() + a.w() && a.y() < b.y() + b.h() && b.y() < a.y() + a.h();
  }

  private void assertThreat(Vector3f direction, String name) throws ReflectiveOperationException {
    final List<Threat> threats = this.world.threats(this.world.tuning().shipWarningTime);
    assertEquals(1, threats.size(), "about to hit");
    field(PlayState.class, "threats").set(this.play, threats);
    final var markers = markersOverRadar();
    final var label = direction == AHEAD ? assertBrackets(markers, name) : assertArrow(markers, name);
    assertTrue(label.text().endsWith(" s"), "the seconds left, not a distance: " + label.text());
  }

  /**
   * Draws the ship's displays as the game does, and checks that the whole radar comes first and that everything after
   * it is exactly what is drawn with the radar off. Returns that: the markers.
   */
  private List<Op> markersOverRadar() throws ReflectiveOperationException {
    this.options.radar = false;
    final var markers = shipHud();
    assertFalse(markers.isEmpty(), "something is marked");
    this.options.radar = true;
    final var all = shipHud();

    final var radar = new Recording();
    @SuppressWarnings("unchecked")
    final var threats = (List<Threat>) field(PlayState.class, "threats").get(this.play);
    Radar.draw(radar, WIDTH, HEIGHT, this.world, this.world.ship().position, camera(), threats);
    final int n = radar.ops.size();
    assertEquals(n + markers.size(), all.size(), "the radar and the markers");
    assertTrue(radar.ops.equals(all.subList(0, n)), "the whole radar is drawn first");
    assertTrue(markers.equals(all.subList(n, all.size())), "then the markers, as without the radar");
    return markers;
  }

  private List<Op> shipHud() throws ReflectiveOperationException {
    final var ui = new Recording();
    Hud.screen(WIDTH, HEIGHT);
    final var m = PlayState.class.getDeclaredMethod("shipHud", UiCanvas.class, int.class, int.class, Vector3f.class,
        Vector3f.class);
    m.setAccessible(true);
    final var ship = this.world.ship().position;
    m.invoke(this.play, ui, WIDTH, HEIGHT, ship, ship);
    return ui.ops;
  }

  /** The label of the brackets around the thing named so, which has no arrow. */
  private static Op assertBrackets(List<Op> markers, String name) {
    assertFalse(hasArrow(markers), name + "is on screen: no arrow");
    return label(markers, name);
  }

  /** The label of the edge arrow to the thing named so. */
  private static Op assertArrow(List<Op> markers, String name) {
    assertTrue(hasArrow(markers), name + "is off screen: an arrow");
    return label(markers, name);
  }

  /** Whether an arrow's first dot, 8 px wide, was drawn. */
  private static boolean hasArrow(List<Op> markers) {
    return markers.stream().anyMatch(o -> o.text() == null && o.w() == 8f && o.h() == 8f && o.a() == 0.9f);
  }

  /** The label itself (drawn last), not its shadow. */
  private static Op label(List<Op> markers, String name) {
    return markers.stream().filter(o -> o.text() != null && o.text().startsWith(name)).reduce((a, b) -> b)
        .orElseThrow(() -> new AssertionError("no label " + name));
  }

  /** The place {@code distance} away from the ship in this direction, as the camera sees it. */
  private Vector3f at(Vector3f direction, float distance) throws ReflectiveOperationException {
    return camera().transform(new Vector3f(direction)).mul(distance).add(this.world.ship().position);
  }

  private Quaternionf camera() throws ReflectiveOperationException {
    return ((Entity) field(PlayState.class, "camera").get(this.play)).transform().rotation();
  }

  /** The game's own list of shots, which it only shows read-only. */
  @SuppressWarnings("unchecked")
  private List<Bullet> bullets() throws ReflectiveOperationException {
    return (List<Bullet>) field(World.class, "bullets").get(this.world);
  }

  private static Field field(Class<?> type, String name) throws ReflectiveOperationException {
    final var f = type.getDeclaredField(name);
    f.setAccessible(true);
    return f;
  }
}
