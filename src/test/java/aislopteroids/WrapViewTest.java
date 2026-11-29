package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import aislopteroids.model.World;

/** Seeing through the walls of the wrapping arena: the copies of things beyond them, and how far they are drawn. */
class WrapViewTest {
  private static final float ARENA = 60f;

  @Test
  void theViewReachesPastTheWallsButLessInASmallArena() {
    assertTrue(WorldView.viewRadius(ARENA) > ARENA, "beyond the nearest wall");
    assertTrue(WorldView.fadeStart(ARENA) < WorldView.viewRadius(ARENA));
    assertTrue(WorldView.fadeStart(ARENA) > ARENA * Math.sqrt(3),
        "the nearest copy of anything, even in the arena's far corner, is solid: only copies beyond the walls fade");
    assertTrue(WorldView.fadeStart(20f) > 20f * Math.sqrt(3));
    assertTrue(WorldView.viewRadius(20f) < WorldView.viewRadius(ARENA));
  }

  @Test
  void somethingRightAtTheWallIsSeenOnBothSides() {
    final var viewer = new Vector3f();
    final var near = World.delta(viewer, new Vector3f(ARENA - 1f, 0f, 0f), new Vector3f(), ARENA);
    final List<Vector3f> out = new ArrayList<>();
    final int n = WorldView.images(near, viewer, ARENA, 2f, out);
    assertEquals(ARENA - 1f, out.get(0).x, 1e-3f, "the nearest first");
    assertTrue(out.subList(1, n).stream().anyMatch(c -> c.distance(new Vector3f(-ARENA - 1f, 0f, 0f)) < 1e-3f),
        "and its copy through the opposite wall");
  }

  @Test
  void everyCopyIsInViewAndInItsOwnCell() {
    final var random = new java.util.Random(3L);
    final List<Vector3f> out = new ArrayList<>();
    for (int t = 0; t < 200; t++) {
      final var viewer = new Vector3f(rnd(random), rnd(random), rnd(random));
      final var at = new Vector3f(rnd(random), rnd(random), rnd(random));
      final var near = World.delta(viewer, at, new Vector3f(), ARENA).add(viewer);
      final int n = WorldView.images(near, viewer, ARENA, 3f, out);
      assertTrue(n >= 1 && n <= 27, "n = " + n);
      assertTrue(out.get(0).equals(near, 1e-4f));
      final Set<String> cells = new HashSet<>();
      for (int i = 0; i < n; i++) {
        final var c = out.get(i);
        if (i > 0) {
          assertTrue(c.distance(viewer) < WorldView.viewRadius(ARENA) + 3f, "in view");
          assertTrue(c.distance(viewer) >= near.distance(viewer) - 1e-3f, "the nearest one first");
        }
        final var steps = new Vector3f(c).sub(near).div(2f * ARENA);
        assertTrue(steps.equals(new Vector3f(Math.round(steps.x), Math.round(steps.y), Math.round(steps.z)), 1e-4f),
            "a whole number of arenas away");
        assertTrue(cells.add(Math.round(steps.x) + "," + Math.round(steps.y) + "," + Math.round(steps.z)), "once");
      }
    }
  }

  @Test
  void noCopyInViewIsLeftOut() {
    // brute force over a wide block of cells
    final var viewer = new Vector3f(10f, -20f, 5f);
    final var near = World.delta(viewer, new Vector3f(-50f, 40f, 30f), new Vector3f(), ARENA).add(viewer);
    final List<Vector3f> out = new ArrayList<>();
    final int n = WorldView.images(near, viewer, ARENA, 3f, out);
    int expected = 0;
    final float limit = WorldView.viewRadius(ARENA) + 3f;
    for (int i = -3; i <= 3; i++) {
      for (int j = -3; j <= 3; j++) {
        for (int k = -3; k <= 3; k++) {
          if (new Vector3f(near).add(i * 2f * ARENA, j * 2f * ARENA, k * 2f * ARENA).distance(viewer) < limit
              || i == 0 && j == 0 && k == 0) {
            expected++;
          }
        }
      }
    }
    assertEquals(expected, n);
  }

  private static float rnd(java.util.Random random) {
    return (random.nextFloat() * 2f - 1f) * ARENA;
  }
}
