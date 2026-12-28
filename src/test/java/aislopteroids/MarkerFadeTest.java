package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import engine.render.UiCanvas;
import engine.render.UiFont;

/** A marker of a copy that fades beyond the arena's walls fades as a whole: brackets, backing, label and pips. */
class MarkerFadeTest {
  /** One thing drawn: what it is, and its colour. */
  private record Call(String what, float r, float g, float b, float a) {
  }

  /** Keeps every draw call in order, measuring every character as 8 px wide and a line as 16 px. */
  private static final class Recording implements UiCanvas {
    final List<Call> calls = new ArrayList<>();

    @Override
    public void drawRect(float x, float y, float w, float h, float r, float g, float b, float a) {
      this.calls.add(new Call("rect " + x + "," + y + " " + w + "x" + h, r, g, b, a));
    }

    @Override
    public void drawText(UiFont font, String text, float x, float y, float scale, float r, float g, float b, float a) {
      this.calls.add(new Call("text " + x + "," + y + " " + text, r, g, b, a));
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

  private static List<Call> marker(int height, int pips, float alpha) {
    final int width = height * 16 / 9;
    Hud.screen(width, height);
    final var ui = new Recording();
    assertTrue(OneMarker.brackets(ui, width, height, new Vector3f(0f, 0f, -230f), new Quaternionf(), 70f, "ENEMY 230 m",
        pips, 1f, 0.3f, 0.25f, alpha));
    return ui.calls;
  }

  @Test
  void everyPartOfAMarkerFadesByTheSameFactor() {
    for (int height : new int[] { 720, 1440 }) {
      for (int pips : new int[] { 3, 0 }) {
        final var near = marker(height, pips, 1f);
        final var faded = marker(height, pips, 0.5f);
        // 8 strokes of the corners, the backing, the label and its shadow, and every pip and its shadow
        assertEquals(8 + 1 + 2 + 2 * pips, near.size());
        assertEquals(near.size(), faded.size());
        for (int i = 0; i < near.size(); i++) {
          final var full = near.get(i);
          assertEquals(new Call(full.what(), full.r(), full.g(), full.b(), full.a() * 0.5f), faded.get(i));
        }
        assertEquals(1, near.stream().filter(c -> c.what().startsWith("text") && c.r() == 1f && c.a() == 1f).count(),
            "the near copy's label is at full colour");
      }
    }
  }
}
