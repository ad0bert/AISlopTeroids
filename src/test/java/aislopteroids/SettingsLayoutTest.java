package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.DoubleUnaryOperator;

import org.junit.jupiter.api.Test;

class SettingsLayoutTest {
  /** Line height of text at a scale, like a sans-serif font rasterized at whole pixel sizes (a bit more than its size). */
  private static DoubleUnaryOperator lines(float zoom) {
    return scale -> Math.round(Hud.BASE_SIZE * scale * zoom) * 1.25f;
  }

  private static void fits(int width, int height) {
    final float zoom = Hud.zoomFor(height);
    final var lines = lines(zoom);
    final var layout = SettingsState.layout(height, zoom, lines);
    final float margin = height * SettingsState.MARGIN;
    final float panelBottom = layout.top() + layout.panelHeight();
    final float hintBottom = layout.hintTop() + (float) lines.applyAsDouble(1.1f * layout.shrink());
    final String size = width + "x" + height;
    assertTrue(layout.top() >= margin - 1e-3f, size + ": the panel starts on screen");
    assertTrue(layout.hintTop() >= panelBottom + 8f * zoom * layout.shrink(),
        size + ": a clear gap between the panel's bottom and the hint");
    assertTrue(hintBottom <= height - margin + 1e-3f, size + ": the hint ends on screen");
  }

  @Test
  void thePanelAndTheHintFitWithoutOverlapAtCommonSizes() {
    fits(1920, 1080);
    fits(1440, 900);
    fits(1366, 768);
    fits(1280, 720);
    fits(1024, 768);
    fits(1280, 600);
    fits(1024, 480);
  }

  @Test
  void onlyAShortWindowShrinksThePanel() {
    for (final int height : new int[] { 720, 768, 900, 1080, 1440 }) {
      final float zoom = Hud.zoomFor(height);
      assertEquals(1f, SettingsState.layout(height, zoom, lines(zoom)).shrink(), height + " px high: normal size");
    }
    final var small = SettingsState.layout(600, 1f, lines(1f));
    assertTrue(small.shrink() < 1f && small.shrink() >= SettingsState.MIN_SHRINK, "600 px high: a bit smaller");
  }

  @Test
  void thePanelHeightFollowsItsRows() {
    // one more widget row makes the panel one widget (line + padding above and below) plus spacing taller
    final float lh = 23f;
    final float base = SettingsState.panelHeight(lh, 1f);
    assertEquals(lh + 14f + 7f + 3 * (lh + 5f) + 10 * (lh + 14f + 5f) + 12f + 10f + 7f - 5f, base, 1e-3f);
    assertEquals(2f * base, SettingsState.panelHeight(2f * lh, 2f), 1e-3f, "it grows with the window");
  }
}
