package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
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

/**
 * The dark backing behind marker labels (and their pips), so they read over the bright cockpit dashboard, and the sizes
 * of the markers and the crosshair, which grow with the window.
 */
class MarkerBackingTest {
  /**
   * Keeps every rectangle and text drawn, measuring every character as half the font's size wide and a line as 1.25
   * times its size high (so text grows with the window, as with real fonts).
   */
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
      return text.length() * font.size() / 2f * scale;
    }

    @Override
    public float lineHeight(UiFont font, float scale) {
      return font.size() * 1.25f * scale;
    }

    /** The backing: the dark, see-through rectangle drawn before the label. */
    float[] backing() {
      final var dark = this.rects.stream().filter(r -> r[4] + r[5] + r[6] < 0.1f && r[2] > Hud.pip() + 2f * Hud.pipShadow()).toList();
      assertEquals(1, dark.size(), "one backing");
      return dark.getFirst();
    }

    /** The pips and corners in the marker's colour (not the shadows, not the backing). */
    List<float[]> coloured() {
      return this.rects.stream().filter(r -> r[4] > 0.5f).toList();
    }
  }

  private static final float[] RED = { 1f, 0.3f, 0.25f };
  /** Window heights at zoom 1, 2 and 3 (720p, 1440p, 4K), with their 16:9 widths. */
  private static final int[][] SCREENS = { { 1280, 720 }, { 2560, 1440 }, { 3840, 2160 } };

  /** Width, height and the zoom expected there; a window smaller than 720 px does not shrink anything. */
  private static final int[][] SCALED_SCREENS = { { 800, 600, 1 }, { 1280, 720, 1 }, { 2560, 1440, 2 },
      { 3840, 2160, 3 } };

  @Test
  void pipsAndPaddingAreTheirSizeAtZoomOneTimesTheZoom() {
    Hud.screen(1280, 720);
    assertEquals(6f, Hud.pip());
    assertEquals(4f, Hud.pipGap());
    assertEquals(1f, Hud.pipShadow());
    assertEquals(4f, Hud.labelPadX());
    assertEquals(2f, Hud.labelPadY());
    assertEquals(4f, Hud.labelGap());
    Hud.screen(800, 600); // smaller windows never shrink them
    assertEquals(6f, Hud.pip());
    assertEquals(2f, Hud.labelPadY());
    for (int[] screen : SCREENS) {
      Hud.screen(screen[0], screen[1]);
      final float z = Hud.zoom();
      assertEquals(screen[1] / 720f, z, 1e-6f);
      assertEquals(6f * z, Hud.pip(), 1e-4f);
      assertEquals(4f * z, Hud.pipGap(), 1e-4f);
      assertEquals(4f * z, Hud.labelPadX(), 1e-4f);
      assertEquals(2f * z, Hud.labelPadY(), 1e-4f);
      assertEquals(3 * (6f + 4f) * z, Hud.pipsWidth(3), 1e-4f);
      assertTrue(Hud.labelGap() > Hud.labelPadY(), "the backing stays clear of the brackets at zoom " + z);
    }
    Hud.screen(1280, 720);
  }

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
    for (int[] screen : SCREENS) {
      for (int pips : new int[] { 4, 3, 0 }) {
        bracketsLabel(screen[0], screen[1], pips);
      }
    }
    Hud.screen(1280, 720);
  }

  private static void bracketsLabel(int width, int height, int pips) {
    Hud.screen(width, height);
    final String at = " (" + height + " px, " + pips + " pips)";
    final var ui = new Recording();
    // low on the screen, where the cockpit's dashboard is
    final var to = new Vector3f(0f, -3f, -10f);
    final float alpha = 0.6f; // a copy beyond the walls, fading
    assertTrue(OneMarker.brackets(ui, width, height, to, new Quaternionf(), 70f, "ENEMY 135 m", pips, RED[0], RED[1],
        RED[2], alpha));
    final float[] box = ui.backing();
    assertEquals(0.65f * alpha, box[7], 1e-4f, "see-through, and fading with the marker");
    assertEquals(2, ui.texts.size(), "the label and its shadow");
    for (float[] text : ui.texts) {
      assertInside(box, text, "the label (and its shadow)" + at);
    }
    final var coloured = ui.coloured();
    final var pipRects = pipsIn(coloured);
    assertEquals(pips, pipRects.size());
    assertPips(ui, box, pipRects, at);
    final var corners = coloured.stream().filter(r -> !pipRects.contains(r)).toList();
    assertEquals(8, corners.size(), "four corners of two strokes each");
    for (float[] corner : corners) {
      assertFalse(overlap(box, corner), "the backing covers a bracket" + at);
      assertEquals(RED[0], corner[4]);
      assertEquals(RED[1], corner[5]);
    }
    // the marked thing is in the middle of the brackets, above the backing
    final float[] target = Hud.project(to, width, height, 70f);
    assertTrue(target[1] < box[1], "the backing is below the target" + at);
    assertTrue(ui.texts.stream().anyMatch(t -> t[4] == RED[0] && t[5] == RED[1] && t[6] == RED[2]),
        "the label keeps its colour");
  }

  @Test
  void edgeArrowsLabelSitsOnABackingThatLeavesTheDotsFree() {
    for (int[] screen : SCREENS) {
      final int width = screen[0];
      final int height = screen[1];
      for (int pips : new int[] { 4, 3, 0 }) {
        for (int deg = 0; deg < 360; deg += 15) {
          Hud.screen(width, height);
          final String at = " at " + deg + " deg (" + height + " px, " + pips + " pips)";
          final var ui = new Recording();
          final float a = (float) Math.toRadians(deg);
          // behind the camera, so the arrow points its way at the edge
          final var to = new Vector3f((float) Math.cos(a), (float) Math.sin(a), 5f);
          OneMarker.arrow(ui, width, height, to, new Quaternionf(), "ENEMY 135 m", pips, 1f, 0.7f, 0.15f);
          final float[] box = ui.backing();
          assertEquals(0.65f, box[7], 1e-4f);
          assertEquals(2, ui.texts.size(), "the label and its shadow");
          for (float[] text : ui.texts) {
            assertInside(box, text, "the label" + at);
          }
          final var coloured = ui.coloured();
          final var pipRects = pipsIn(coloured);
          assertEquals(pips, pipRects.size());
          assertPips(ui, box, pipRects, at);
          for (float[] dot : coloured.stream().filter(r -> !pipRects.contains(r)).toList()) {
            assertFalse(overlap(box, dot), "the backing covers the arrow" + at);
          }
        }
      }
    }
    Hud.screen(1280, 720);
  }

  @Test
  void bracketsAreTheirSizeAtZoomOneTimesTheZoom() {
    // the nearest (biggest), a middling and the farthest (smallest) brackets: half their size at zoom 1
    final float[][] sizes = { { 5f, 60f }, { 40f, 30f }, { 200f, 14f } };
    for (int[] screen : SCALED_SCREENS) {
      final int width = screen[0];
      final int height = screen[1];
      final float z = screen[2];
      for (float[] size : sizes) {
        Hud.screen(width, height);
        final var ui = new Recording();
        assertTrue(OneMarker.brackets(ui, width, height, new Vector3f(0f, 0f, -size[0]), new Quaternionf(), 70f, "ROCK",
            0, RED[0], RED[1], RED[2], 1f));
        final float s = size[1];
        final float[][] atZoomOne = { // two strokes per corner, 10 by 2, from the corner inwards
            { -s, -s, 10f, 2f }, { -s, -s, 2f, 10f }, { s - 10f, -s, 10f, 2f }, { s - 2f, -s, 2f, 10f },
            { -s, s - 2f, 10f, 2f }, { -s, s - 10f, 2f, 10f }, { s - 10f, s - 2f, 10f, 2f },
            { s - 2f, s - 10f, 2f, 10f } };
        assertScaled(atZoomOne, ui.coloured(), width / 2f, height / 2f, z,
            "brackets " + size[0] + " m away, " + height);
      }
    }
    Hud.screen(1280, 720);
  }

  @Test
  void edgeArrowsAreTheirSizeAtZoomOneTimesTheZoom() {
    for (int[] screen : SCALED_SCREENS) {
      final int width = screen[0];
      final int height = screen[1];
      final float z = screen[2];
      Hud.screen(width, height);
      final var ui = new Recording();
      OneMarker.arrow(ui, width, height, new Vector3f(1f, 0f, 0f), new Quaternionf(), "ROCK", 0, RED[0], RED[1],
          RED[2]);
      final float[][] atZoomOne = { // from the first dot's middle to the right: 8 to 3.5 px, 7 px apart
          { -4f, -4f, 8f, 8f }, { 7f - 3.25f, -3.25f, 6.5f, 6.5f }, { 14f - 2.5f, -2.5f, 5f, 5f },
          { 21f - 1.75f, -1.75f, 3.5f, 3.5f } };
      final float x = width / 2f + 0.4f * height;
      assertScaled(atZoomOne, ui.coloured(), x, height / 2f, z, "arrow, " + height);
      final float[] box = ui.backing();
      assertEquals(10f * z, x - (box[0] + box[2]), 1e-3f, "from the backing to the first dot's middle, " + height);
    }
    Hud.screen(1280, 720);
  }

  @Test
  void theCrosshairIsItsSizeAtZoomOneTimesTheZoomAndTheShieldLabelKeepsClearOfIt() {
    for (int[] screen : SCALED_SCREENS) {
      final int width = screen[0];
      final int height = screen[1];
      final float z = screen[2];
      Hud.screen(width, height);
      final var ui = new Recording();
      Hud.crosshair(ui, width, height);
      final float[][] atZoomOne = { { -10f, -1f, 7f, 2f }, { 3f, -1f, 7f, 2f }, { -1f, -10f, 2f, 7f },
          { -1f, 3f, 2f, 7f } };
      assertScaled(atZoomOne, ui.coloured(), width / 2f, height / 2f, z, "crosshair, " + height);
      final float shield = Hud.belowCrosshair(height);
      assertEquals(height / 2f + 24f * z, shield, 1e-3f, "the shield label, " + height);
      for (float[] bar : ui.coloured()) {
        assertTrue(bar[1] + bar[3] < shield, "the shield label is clear of the crosshair, " + height);
      }
    }
    Hud.screen(1280, 720);
  }

  /** The rectangles (x, y from {@code cx, cy}, width, height at zoom 1) are drawn {@code z} times as big, in order. */
  private static void assertScaled(float[][] atZoomOne, List<float[]> drawn, float cx, float cy, float z, String what) {
    assertEquals(atZoomOne.length, drawn.size(), what);
    for (int i = 0; i < atZoomOne.length; i++) {
      final float[] e = atZoomOne[i];
      final float[] r = drawn.get(i);
      final var expected = new float[] { cx + e[0] * z, cy + e[1] * z, e[2] * z, e[3] * z };
      assertArrayEquals(expected, new float[] { r[0], r[1], r[2], r[3] }, 1e-2f, what + " px, rectangle " + i);
    }
  }

  @Test
  void pipsGrowInProportionToTheLabelText() {
    final float[] ratio = new float[SCREENS.length];
    for (int i = 0; i < SCREENS.length; i++) {
      Hud.screen(SCREENS[i][0], SCREENS[i][1]);
      final var ui = new Recording();
      OneMarker.brackets(ui, SCREENS[i][0], SCREENS[i][1], new Vector3f(0f, 0f, -10f), new Quaternionf(), 70f,
          "ENEMY 135 m", 3, RED[0], RED[1], RED[2], 1f);
      final float pip = pipsIn(ui.coloured()).getFirst()[2];
      ratio[i] = pip / ui.texts.getFirst()[3];
    }
    for (float r : ratio) {
      assertEquals(ratio[0], r, 0.02f, "a pip's size to the line's height");
    }
    Hud.screen(1280, 720);
  }

  /** The pips among the marker's coloured rectangles: squares of the pip's size now. */
  private static List<float[]> pipsIn(List<float[]> coloured) {
    return coloured.stream().filter(r -> r[2] == Hud.pip() && r[3] == Hud.pip()).toList();
  }

  /** Every pip and its shadow are on the backing, spaced by the pip gap, and vertically centred on the text line. */
  private static void assertPips(Recording ui, float[] box, List<float[]> pipRects, String at) {
    final float[] text = ui.texts.getLast(); // the label itself, drawn after its shadow
    final var shadows = ui.rects.stream()
        .filter(r -> r[4] == 0f && r[5] == 0f && r[6] == 0f && r[2] == Hud.pip() && r[3] == Hud.pip()).toList();
    assertEquals(pipRects.size(), shadows.size(), "a shadow per pip" + at);
    for (int i = 0; i < pipRects.size(); i++) {
      final float[] pip = pipRects.get(i);
      assertInside(box, pip, "a pip" + at);
      assertInside(box, shadows.get(i), "a pip's shadow" + at);
      assertEquals(text[0] + text[2] + Hud.pipGap() + i * (Hud.pip() + Hud.pipGap()), pip[0], 1e-3f, "spacing" + at);
      assertEquals(text[1] + text[3] / 2f, pip[1] + pip[3] / 2f, 1e-3f, "centred on the line" + at);
    }
  }

  @Test
  void bracketsLabelStaysWholeOnScreenNearTheEdges() {
    final float fov = 70f;
    final float edgeX = 0.949f;
    final float edgeY = 0.899f;
    // far left, far right, bottom, and the bottom corners, of the range where brackets are drawn
    final float[][] spots = { { -edgeX, 0f }, { edgeX, 0f }, { 0f, -edgeY }, { -edgeX, -edgeY }, { edgeX, -edgeY },
        { -edgeX, edgeY }, { edgeX, edgeY } };
    for (int[] screen : new int[][] { { 1280, 800 }, { 640, 400 }, { 1280, 720 }, { 2560, 1440 }, { 3840, 2160 } }) {
      final int width = screen[0];
      final int height = screen[1];
      for (int pips : new int[] { 3, 0 }) {
        for (float distance : new float[] { 15f, 60f, 400f }) { // the biggest, a middling and the smallest brackets
          for (float[] spot : spots) {
            Hud.screen(width, height);
            final var ui = new Recording();
            final var to = at(spot[0], spot[1], distance, width, height, fov);
            final String what = width + "x" + height + " " + pips + " pips at " + spot[0] + ", " + spot[1] + ", "
                + distance + " m";
            assertTrue(OneMarker.brackets(ui, width, height, to, new Quaternionf(), fov, "ENEMY 135 m", pips, RED[0],
                RED[1], RED[2], 1f), what);
            final float[] box = ui.backing();
            assertInside(new float[] { 0f, 0f, width, height }, box, "the backing (" + what + ")");
            for (float[] text : ui.texts) {
              assertInside(box, text, "the label (" + what + ")");
            }
            final var coloured = ui.coloured();
            final var pipRects = pipsIn(coloured);
            assertEquals(pips, pipRects.size());
            for (float[] pip : pipRects) {
              assertInside(box, new float[] { pip[0], pip[1], pip[2] + Hud.pipShadow(),
                  pip[3] + Hud.pipShadow() }, "a pip (" + what + ")");
            }
            final var corners = coloured.stream().filter(r -> !pipRects.contains(r)).toList();
            assertEquals(8, corners.size());
            for (float[] corner : corners) {
              assertFalse(overlap(box, corner), "the backing covers a bracket (" + what + ")");
            }
            final float[] target = Hud.project(to, width, height, fov);
            assertFalse(overlap(box, new float[] { target[0] - 1f, target[1] - 1f, 2f, 2f }),
                "the backing covers the target (" + what + ")");
          }
        }
      }
    }
  }

  @Test
  void bracketsLabelAwayFromTheEdgesIsCentredBelowTheBrackets() {
    Hud.screen(1280, 720);
    for (int pips : new int[] { 3, 0 }) {
      final float w = 88f;
      final float h = 16f;
      final float[] at = Hud.bracketsLabel(640f, 300f, 40f, w, pips, h, 1280, 800);
      assertEquals(640f - (w + Hud.pipsWidth(pips)) / 2f, at[0], 1e-4f, "centred");
      assertEquals(300f + 40f + Hud.labelGap(), at[1], 1e-4f, "below the brackets");
    }
    // only as far sideways as needed: the backing just touches the edge
    final float[] left = Hud.bracketsLabel(10f, 300f, 40f, 88f, 3, 16f, 1280, 800);
    assertEquals(0f, Hud.labelBacking(left[0], left[1], 88f, 3, 16f)[0], 1e-4f);
    final float[] right = Hud.bracketsLabel(1270f, 300f, 40f, 88f, 3, 16f, 1280, 800);
    final float[] box = Hud.labelBacking(right[0], right[1], 88f, 3, 16f);
    assertEquals(1280f, box[0] + box[2], 1e-4f);
  }

  /** The way to something seen at {@code nx, ny} (-1 to 1, as the brackets measure it), {@code distance} ahead. */
  private static Vector3f at(float nx, float ny, float distance, int width, int height, float fov) {
    final float tanHalf = (float) Math.tan(Math.toRadians(fov) / 2);
    final float aspect = (float) width / height;
    return new Vector3f(nx * tanHalf * aspect * distance, ny * tanHalf * distance, -distance);
  }

  private static void assertInside(float[] box, float[] r, String what) {
    assertTrue(r[0] >= box[0] && r[1] >= box[1] && r[0] + r[2] <= box[0] + box[2] && r[1] + r[3] <= box[1] + box[3],
        what + " is on the backing");
  }

  private static boolean overlap(float[] a, float[] b) {
    return a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3];
  }
}
