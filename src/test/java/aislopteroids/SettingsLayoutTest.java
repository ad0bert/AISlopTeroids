package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import engine.input.InputState;
import engine.render.UiCanvas;
import engine.render.UiFont;
import engine.ui.Clipboard;
import engine.ui.Gui;

/** Lays the real options panel out with the engine's {@link Gui} on a canvas that records what is drawn. */
class SettingsLayoutTest {
  /** Text like a sans-serif font at its pixel size: lines a bit taller than the size; records the rectangles drawn. */
  static final class FakeCanvas implements UiCanvas {
    final List<float[]> rects = new ArrayList<>();

    @Override
    public void drawRect(float x, float y, float w, float h, float r, float g, float b, float a) {
      this.rects.add(new float[] { x, y, w, h });
    }

    @Override
    public void drawText(UiFont font, String text, float x, float y, float scale, float r, float g, float b,
        float a) {
    }

    @Override
    public float textWidth(UiFont font, String text, float scale) {
      return text.codePointCount(0, text.length()) * 0.55f * font.size() * scale;
    }

    @Override
    public float lineHeight(UiFont font, float scale) {
      return font.size() * 1.25f * scale;
    }
  }

  private static Gui newGui() {
    return new Gui(new InputState(), Clipboard.inMemory());
  }

  /** The game's panel with {@code extra} more buttons at its end. */
  private static SettingsState.Rows rows(int extra) {
    return (g, z) -> {
      final var click = SettingsState.rows(g, new Options(), z);
      for (int i = 0; i < extra; i++) {
        g.button("Extra " + i);
      }
      return click;
    };
  }

  private static SettingsState.Layout layout(FakeCanvas canvas, int width, int height, SettingsState.Rows rows) {
    Hud.screen(width, height);
    final var measuring = newGui();
    return SettingsState.layout(height, Hud.zoom(), scale -> canvas.lineHeight(Hud.font((float) scale), 1f),
        shrink -> SettingsState.measure(measuring, canvas, width, height, (float) shrink, rows));
  }

  /** Places and draws the panel as the game does, and checks what was drawn: the panel, then the hint, on screen. */
  private static SettingsState.Layout fits(int width, int height, int extra) {
    final var canvas = new FakeCanvas();
    final var rows = rows(extra);
    final var layout = layout(canvas, width, height, rows);
    final float z = Hud.zoom() * layout.shrink();
    final float panelWidth = SettingsState.PANEL_WIDTH * z;
    final var gui = newGui();
    SettingsState.style(gui.style, layout.shrink());
    for (int frame = 0; frame < 2; frame++) { // the panel's background is as tall as it was in the last frame
      canvas.rects.clear();
      gui.begin(canvas, width, height, true);
      gui.beginPanel(SettingsState.TITLE, (width - panelWidth) / 2f, layout.top(), panelWidth);
      rows.draw(gui, z);
      gui.endPanel();
      gui.end();
    }
    final String size = width + "x" + height + " with " + extra + " extra rows";
    final float panelHeight = gui.panelHeight(SettingsState.TITLE);
    assertEquals(panelHeight, layout.panelHeight(), 1e-3f, size + ": placed by the height the Gui measures");
    final float margin = height * SettingsState.MARGIN;
    float bottom = 0f;
    for (final var r : canvas.rects) {
      assertTrue(r[1] >= margin - 1e-3f, size + ": the panel starts on screen");
      bottom = Math.max(bottom, r[1] + r[3]);
    }
    assertEquals(layout.top() + panelHeight, bottom, 1e-3f, size + ": the background covers the whole panel");
    final var hintFont = Hud.font(SettingsState.HINT_SCALE * layout.shrink());
    final float hintBottom = layout.hintTop() + canvas.lineHeight(hintFont, 1f);
    assertTrue(layout.hintTop() >= bottom + 8f * z, size + ": a clear gap between the panel's bottom and the hint");
    assertTrue(hintBottom <= height - margin + 1e-3f, size + ": the hint ends on screen");
    final float hintWidth = canvas.textWidth(hintFont, SettingsState.HINT, 1f);
    final var box = SettingsState.hintBox(width, layout.hintTop(), hintWidth, canvas.lineHeight(hintFont, 1f), z);
    assertTrue(box[0] < (width - hintWidth) / 2f && box[0] + box[2] > (width + hintWidth) / 2f,
        size + ": the box behind the hint is wider than its text");
    assertTrue(box[1] < layout.hintTop() && box[1] + box[3] > hintBottom,
        size + ": the box behind the hint is taller than its text");
    assertTrue(box[1] >= bottom + 4f * z, size + ": the box behind the hint does not touch the panel");
    assertTrue(box[0] >= 0f && box[1] + box[3] <= height, size + ": the box behind the hint is inside the window");
    return layout;
  }

  @Test
  void thePanelAndTheHintFitWithoutOverlapAtCommonSizes() {
    for (final int[] size : new int[][] { { 1920, 1080 }, { 1440, 900 }, { 1366, 768 }, { 1280, 800 }, { 1280, 720 },
        { 1024, 768 }, { 1280, 600 }, { 1024, 480 }, { 800, 450 } }) {
      fits(size[0], size[1], 0);
    }
  }

  @Test
  void moreRowsStillFitInAShortWindow() {
    for (final int[] size : new int[][] { { 1280, 600 }, { 800, 450 } }) {
      final var base = fits(size[0], size[1], 0);
      final var more = fits(size[0], size[1], 2);
      assertTrue(more.shrink() < base.shrink(), size[1] + " px high: two more rows make the panel smaller");
    }
    fits(1920, 1080, 2);
    Hud.screen(1280, 720);
    final var canvas = new FakeCanvas();
    final float base = SettingsState.measure(newGui(), canvas, 1280, 720, 1f, rows(0));
    final float more = SettingsState.measure(newGui(), canvas, 1280, 720, 1f, rows(2));
    // a line and the padding round it (zoom 1 at 720 px high)
    final float button = canvas.lineHeight(Hud.font(SettingsState.TEXT_SCALE), 1f) + 2f * SettingsState.PADDING;
    assertEquals(2f * (button + SettingsState.SPACING), more - base, 1e-3f,
        "two more buttons, each followed by the spacing");
  }

  @Test
  void onlyAShortWindowShrinksThePanel() {
    for (final int height : new int[] { 720, 768, 800, 900, 1080, 1440 }) {
      assertEquals(1f, layout(new FakeCanvas(), 1280, height, rows(0)).shrink(), height + " px high: normal size");
    }
    final var small = layout(new FakeCanvas(), 1280, 600, rows(0));
    assertTrue(small.shrink() < 1f && small.shrink() >= SettingsState.MIN_SHRINK, "600 px high: a bit smaller");
  }
}
