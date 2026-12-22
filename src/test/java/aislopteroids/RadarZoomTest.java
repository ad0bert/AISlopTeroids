package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import aislopteroids.model.Asteroid;
import aislopteroids.model.Threat;
import aislopteroids.model.World;
import engine.render.UiCanvas;
import engine.render.UiFont;

/** What the radar draws grows with the window, as its radius does, and stays as it was at 720 px and below. */
class RadarZoomTest {
  private static final float[] ROCK = { 0.8f, 0.78f, 0.72f };
  private static final float[] ENEMY = { 1f, 0.3f, 0.25f };

  /** Keeps every rectangle drawn; the radar has no text. */
  private static final class Recording implements UiCanvas {
    final List<float[]> rects = new ArrayList<>(); // x, y, w, h, r, g, b, a

    @Override
    public void drawRect(float x, float y, float w, float h, float r, float g, float b, float a) {
      this.rects.add(new float[] { x, y, w, h, r, g, b, a });
    }

    @Override
    public void drawText(UiFont font, String text, float x, float y, float scale, float r, float g, float b, float a) {
      throw new AssertionError("no text on the radar");
    }

    @Override
    public float textWidth(UiFont font, String text, float scale) {
      return 0f;
    }

    @Override
    public float lineHeight(UiFont font, float scale) {
      return 0f;
    }

    /** The rectangles of this colour and opacity, in the order they were drawn. */
    List<float[]> of(float[] rgb, float alpha) {
      return this.rects.stream().filter(r -> r[4] == rgb[0] && r[5] == rgb[1] && r[6] == rgb[2] && r[7] == alpha)
          .toList();
    }
  }

  @AfterEach
  void backToTheUsualWindow() {
    Hud.screen(1280, 720);
  }

  /** The radar with a big rock ahead, a big rock about to hit from the right and above, and the big enemy ship. */
  private static Recording draw(int width, int height) {
    final var world = World.newGame(1);
    world.clearAsteroids();
    final var ship = new Vector3f(world.ship().position);
    world.addAsteroid(Asteroid.Size.BIG, new Vector3f(ship).add(0f, 0f, -50f), new Vector3f());
    final var toThreat = new Vector3f(60f, 20f, 0f);
    final var hitting = world.addAsteroid(Asteroid.Size.BIG, new Vector3f(ship).add(toThreat), new Vector3f());
    world.summonBoss().position.set(ship).add(-40f, -30f, 10f);
    final var ui = new Recording();
    Hud.screen(width, height);
    Radar.draw(ui, width, height, world, ship, new Quaternionf(), List.of(new Threat(hitting, null, toThreat, 1f)));
    return ui;
  }

  @Test
  void blipsAndTheThreatRingGrowWithTheWindow() {
    for (int zoom = 1; zoom <= 3; zoom++) {
      final int width = 1280 * zoom;
      final int height = 720 * zoom;
      final var ui = draw(width, height);
      final var at = " at zoom " + zoom;
      assertSquare(4f * zoom, ui.of(ROCK, 1f), "the rock" + at);
      assertSquare(5f * zoom, ui.of(ENEMY, 1f), "the enemy ship" + at);
      assertSquare(5f * zoom, ui.of(Radar.THREAT, 1f), "the threat" + at);

      // the ring: top, bottom, left, right; its inside is 2 px (times the zoom) clear of the blip all round
      final var ring = ui.of(Radar.THREAT, 0.9f);
      assertEquals(4, ring.size(), "the ring's sides" + at);
      final float[] top = ring.get(0);
      final float[] bottom = ring.get(1);
      final float[] left = ring.get(2);
      final float[] right = ring.get(3);
      assertEquals(11f * zoom, top[2], 1e-3f, "the ring's width" + at);
      assertEquals(11f * zoom, left[3], 1e-3f, "the ring's height" + at);
      assertEquals(zoom, top[3], 1e-3f, "the ring's line" + at);
      assertEquals(zoom, bottom[3], 1e-3f, "the ring's line" + at);
      assertEquals(zoom, left[2], 1e-3f, "the ring's line" + at);
      assertEquals(zoom, right[2], 1e-3f, "the ring's line" + at);
      final float[] blip = ui.of(Radar.THREAT, 1f).getFirst();
      assertEquals(2f * zoom, blip[0] - (left[0] + left[2]), 1e-2f, "the gap on the left" + at);
      assertEquals(2f * zoom, right[0] - (blip[0] + blip[2]), 1e-2f, "the gap on the right" + at);
      assertEquals(2f * zoom, blip[1] - (top[1] + top[3]), 1e-2f, "the gap above" + at);
      assertEquals(2f * zoom, bottom[1] - (blip[1] + blip[3]), 1e-2f, "the gap below" + at);

      final float[] backdrop = ui.rects.getFirst();
      assertTrue(backdrop[0] >= 0f && backdrop[1] >= 0f && backdrop[0] + backdrop[2] <= width
          && backdrop[1] + backdrop[3] <= height, "the backdrop is inside the window" + at);
    }
  }

  /** The radius grows with the window too, so a bigger window shows the same picture, every rectangle scaled. */
  @Test
  void theWholeRadarIsTheSamePictureInABiggerWindow() {
    final var small = draw(1280, 720).rects;
    for (float zoom : new float[] { 1.5f, 2f, 3f }) {
      final var big = draw(Math.round(1280 * zoom), Math.round(720 * zoom)).rects;
      assertEquals(small.size(), big.size());
      for (int i = 0; i < small.size(); i++) {
        final float[] expected = small.get(i).clone();
        for (int k = 0; k < 4; k++) {
          expected[k] *= zoom;
        }
        assertArrayEquals(expected, big.get(i), 5e-3f, "rectangle " + i + " at zoom " + zoom);
      }
    }
  }

  @Test
  void upTo720PixelsHighTheSizesAreTheOnesInPixels() {
    for (int height : new int[] { 480, 600, 720 }) {
      final var rects = draw(1280, height).rects;
      final float r = height * 0.13f;
      final float cx = 1280 - r - 22f;
      final float cy = height - r - 22f;
      assertRect(cx - r - 6f, cy - r - 6f, 2f * r + 12f, 2f * r + 12f, rects.get(0), "the backdrop");
      assertRect(cx + r - 1f, cy - 1f, 2f, 2f, rects.get(1), "the rim's first dot");
      assertRect(cx - r, cy - 0.5f, 2f * r, 1f, rects.get(65), "the line across");
      assertRect(cx - 0.5f, cy - r, 1f, 2f * r, rects.get(66), "the line along");
      assertRect(cx - 3f, cy - 3f, 6f, 6f, rects.get(67), "the ship");
      assertRect(cx - 0.5f, cy - 12f, 1f, 9f, rects.get(68), "the heading");
      // the rock straight ahead, level with the ship: 50 m of the radar's range
      final float y = cy - 50f / (World.newGame(1).arena() * Radar.RANGE_IN_ARENAS) * r;
      assertRect(cx - 1f, y, 1.5f, 0f, rects.get(69), "the rock's stalk");
      assertRect(cx - 2f, y - 2f, 4f, 4f, rects.get(70), "the rock");
      assertRect(cx - 1.5f, y - 0.5f, 3f, 1f, rects.get(71), "the rock's foot");
    }
  }

  private static void assertSquare(float size, List<float[]> blips, String what) {
    assertEquals(1, blips.size(), what);
    assertEquals(size, blips.getFirst()[2], 1e-3f, what);
    assertEquals(size, blips.getFirst()[3], 1e-3f, what);
  }

  private static void assertRect(float x, float y, float w, float h, float[] rect, String what) {
    assertArrayEquals(new float[] { x, y, w, h }, new float[] { rect[0], rect[1], rect[2], rect[3] }, 1e-3f, what);
  }
}
