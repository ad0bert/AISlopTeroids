package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import engine.render.UiCanvas;
import engine.render.UiFont;

/** The dark backing behind marker labels (and their pips), so they read over the bright cockpit dashboard. */
class MarkerBackingTest {
  /** Keeps every rectangle and text drawn, measuring every character as 8 px wide and a line as 16 px. */
  private static final class Recording implements UiCanvas {
    final List<float[]> rects = new ArrayList<>(); // x, y, w, h, r, g, b, a
    final List<float[]> texts = new ArrayList<>(); // x, y, w, h, r, g, b, a

    @Override
    public void drawRect(float x, float y, float w, float h, float r, float g, float b, float a) {
      this.rects.add(new float[] { x, y, w, h, r, g, b, a });
    }

    @Override
    public void drawText(UiFont font, String text, float x, float y, float scale, float r, float g, float b, float a) {
      this.texts.add(new float[] { x, y, textWidth(font, text, scale), lineHeight(font, scale), r, g, b, a });
    }

    @Override
    public float textWidth(UiFont font, String text, float scale) {
      return text.length() * 8f * scale;
    }

    @Override
    public float lineHeight(UiFont font, float scale) {
      return 16f * scale;
    }

    /** The backing: the dark, see-through rectangle drawn before the label. */
    float[] backing() {
      final var dark = this.rects.stream().filter(r -> r[4] + r[5] + r[6] < 0.1f && r[2] > Hud.PIP + 2f).toList();
      assertEquals(1, dark.size(), "one backing");
      return dark.getFirst();
    }

    /** The pips and corners in the marker's colour (not the shadows, not the backing). */
    List<float[]> coloured() {
      return this.rects.stream().filter(r -> r[4] > 0.5f).toList();
    }
  }

  private static final float[] RED = { 1f, 0.3f, 0.25f };

  @Test
  void theBackingCoversTheLabelAndItsPips() {
    for (int pips : new int[] { 3, 0 }) {
      final float[] box = Hud.labelBacking(100f, 200f, 88f, pips, 16f);
      assertTrue(box[0] < 100f && box[1] < 200f, "starts before the label");
      assertTrue(box[0] + box[2] >= 100f + 88f + Hud.pipsWidth(pips) + 1f, "reaches past the last pip and its shadow");
      assertTrue(box[1] + box[3] > 200f + 16f, "below the line");
    }
    assertEquals(Hud.pipsWidth(3), Hud.labelBacking(0f, 0f, 88f, 3, 16f)[2] - Hud.labelBacking(0f, 0f, 88f, 0, 16f)[2],
        1e-4f, "the pips make it wider by their width");
  }

  @Test
  void bracketsLabelSitsOnABackingThatLeavesTheBracketsFree() {
    for (int pips : new int[] { 3, 0 }) {
      Hud.screen(1280, 720);
      final var ui = new Recording();
      // low on the screen, where the cockpit's dashboard is
      final var to = new Vector3f(0f, -3f, -10f);
      final float alpha = 0.6f; // a copy beyond the walls, fading
      assertTrue(Hud.brackets(ui, 1280, 720, to, new Quaternionf(), 70f, "ENEMY 233 m", pips, RED[0], RED[1], RED[2],
          alpha));
      final float[] box = ui.backing();
      assertEquals(0.65f * alpha, box[7], 1e-4f, "see-through, and fading with the marker");
      for (float[] text : ui.texts) {
        assertInside(box, text, "the label (and its shadow)");
      }
      final var coloured = ui.coloured();
      final var pipRects = coloured.stream().filter(r -> r[2] == Hud.PIP && r[3] == Hud.PIP).toList();
      assertEquals(pips, pipRects.size());
      for (float[] pip : pipRects) {
        assertInside(box, pip, "a pip");
        assertInside(box, new float[] { pip[0] + 1f, pip[1] + 1f, pip[2], pip[3] }, "a pip's shadow");
      }
      final var corners = coloured.stream().filter(r -> !pipRects.contains(r)).toList();
      assertEquals(8, corners.size(), "four corners of two strokes each");
      for (float[] corner : corners) {
        assertFalse(overlap(box, corner), "the backing covers a bracket");
        assertEquals(RED[0], corner[4]);
        assertEquals(RED[1], corner[5]);
      }
      // the marked thing is in the middle of the brackets, above the backing
      final float[] target = Hud.project(to, 1280, 720, 70f);
      assertTrue(target[1] < box[1], "the backing is below the target");
      assertTrue(ui.texts.stream().anyMatch(t -> t[4] == RED[0] && t[5] == RED[1] && t[6] == RED[2]),
          "the label keeps its colour");
    }
  }

  @Test
  void edgeArrowsLabelSitsOnABackingThatLeavesTheDotsFree() {
    for (int pips : new int[] { 3, 0 }) {
      for (int deg = 0; deg < 360; deg += 15) {
        Hud.screen(1280, 720);
        final var ui = new Recording();
        final float a = (float) Math.toRadians(deg);
        // behind the camera, so the arrow points its way at the edge
        final var to = new Vector3f((float) Math.cos(a), (float) Math.sin(a), 5f);
        Hud.arrow(ui, 1280, 720, to, new Quaternionf(), "ENEMY 233 m", pips, 1f, 0.7f, 0.15f);
        final float[] box = ui.backing();
        assertEquals(0.65f, box[7], 1e-4f);
        for (float[] text : ui.texts) {
          assertInside(box, text, "the label at " + deg + " deg");
        }
        final var coloured = ui.coloured();
        final var pipRects = coloured.stream().filter(r -> r[2] == Hud.PIP && r[3] == Hud.PIP).toList();
        assertEquals(pips, pipRects.size());
        for (float[] pip : pipRects) {
          assertInside(box, pip, "a pip at " + deg + " deg");
        }
        for (float[] dot : coloured.stream().filter(r -> !pipRects.contains(r)).toList()) {
          assertFalse(overlap(box, dot), "the backing covers the arrow at " + deg + " deg");
        }
      }
    }
  }

  private static void assertInside(float[] box, float[] r, String what) {
    assertTrue(r[0] >= box[0] && r[1] >= box[1] && r[0] + r[2] <= box[0] + box[2] && r[1] + r[3] <= box[1] + box[3],
        what + " is on the backing");
  }

  private static boolean overlap(float[] a, float[] b) {
    return a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3];
  }
}
