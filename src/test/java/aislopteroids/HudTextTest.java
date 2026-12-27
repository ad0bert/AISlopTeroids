package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import aislopteroids.model.Boss;

class HudTextTest {
  @Test
  void theLeavingAndLeftMessagesNameTheKindOfEnemyShip() {
    assertEquals("ENEMY SHIP LEAVING", PlayState.leaving(Boss.Kind.BIG));
    assertEquals("SCOUT LEAVING", PlayState.leaving(Boss.Kind.SCOUT));
    assertEquals("THE ENEMY SHIP LEFT", PlayState.left(Boss.Kind.BIG));
    assertEquals("THE SCOUT LEFT", PlayState.left(Boss.Kind.SCOUT));
  }

  @Test
  void textGrowsWithTheWindowButNeverShrinks() {
    assertEquals(1f, Hud.zoomFor(720));
    assertEquals(1.5f, Hud.zoomFor(1080));
    assertEquals(2f, Hud.zoomFor(1440));
    assertEquals(1f, Hud.zoomFor(480), "a small window keeps the text readable");
    assertEquals(3f, Hud.zoomFor(10000), "with a limit");
  }

  @Test
  void eachSizeHasItsOwnSharpFont() {
    Hud.screen(1280, 720);
    assertEquals(16, Hud.font(1f).size());
    assertEquals(19, Hud.font(1.2f).size(), "rasterized at the size it is shown at, not stretched");
    Hud.screen(1920, 1080);
    assertEquals(29, Hud.font(1.2f).size());
    assertSame(Hud.font(1.2f), Hud.font(1.2f), "made once per size");
    Hud.screen(1280, 720);
  }

  @Test
  void anArrowsLabelNeverCoversItsDotsWhateverTheDirection() {
    Hud.screen(1280, 720);
    final float x = 640f;
    final float y = 400f;
    final float w = 85f; // about "SHOT 0.8 s"
    final float h = 19f;
    for (int deg = 0; deg < 360; deg += 5) {
      final float dx = (float) Math.cos(Math.toRadians(deg));
      final float dy = (float) Math.sin(Math.toRadians(deg));
      final float[] at = Hud.arrowLabel(x, y, dx, dy, w, h, List.of());
      // the dots run from the ring point outwards up to 21 px, the first one 8 px wide
      for (float t = 0f; t <= 21f; t += 1f) {
        final float px = x + dx * t;
        final float py = y + dy * t;
        assertFalse(overlap(at, new float[] { px - 4f, py - 4f, 8f, 8f }), "label over the dots at " + deg + " deg");
      }
      // and it is inside, close to the arrow
      final float cx = at[0] + w / 2f - x;
      final float cy = at[1] + h / 2f - y;
      assertTrue(cx * dx + cy * dy < 0f, "inwards at " + deg + " deg");
      assertTrue(Math.hypot(cx, cy) < w, "near its arrow at " + deg + " deg");
    }
  }

  @Test
  void labelsOfArrowsInNearbyDirectionsDoNotStack() {
    Hud.screen(1280, 720);
    final List<float[]> taken = new ArrayList<>();
    for (int deg : new int[] { 0, 3, 6, 180, 90, 93 }) {
      final float dx = (float) Math.cos(Math.toRadians(deg));
      final float dy = (float) Math.sin(Math.toRadians(deg));
      final float[] at = Hud.arrowLabel(640f + dx * 320f, 400f + dy * 320f, dx, dy, 85f, 19f, taken);
      for (float[] other : taken) {
        assertFalse(overlap(at, other), "label at " + deg + " deg covers another one");
      }
      taken.add(at);
    }
  }

  private static boolean overlap(float[] a, float[] b) {
    return a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3];
  }
}
