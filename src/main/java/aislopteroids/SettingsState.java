package aislopteroids;

import java.util.function.DoubleUnaryOperator;

import engine.core.Engine;
import engine.core.GameState;
import engine.render.UiCanvas;
import engine.ui.Gui;

/**
 * The options panel, opened with O from the title screen or the pause menu: mouse sensitivity, inverted look, gamepad
 * rumble, volumes,
 * fullscreen, vsync, graphics quality, the radar, the threat warning and the view. Changes take effect at once and are saved when the
 * panel closes (Done, or O again).
 */
final class SettingsState implements GameState {
  /** The panel's width in a window {@link Hud#BASE_HEIGHT} high; it grows with the window, as the text does. */
  private static final float PANEL_WIDTH = 420f;
  /** The panel's text size, as a scale of {@link Hud#BASE_SIZE}. */
  private static final float TEXT_SCALE = 1.15f;
  /** The size of the "O or Done to close" hint under the panel, as a scale of {@link Hud#BASE_SIZE}. */
  private static final float HINT_SCALE = 1.1f;
  /** Padding inside the panel's widgets and between them, in a window {@link Hud#BASE_HEIGHT} high. */
  private static final float PADDING = 7f;
  private static final float SPACING = 5f;
  /** The gap before each section label ("Sound", "Screen") and before the Defaults / Done row. */
  private static final float SECTION_GAP = 6f;
  private static final float BUTTONS_GAP = 10f;
  /**
   * What the panel holds, top to bottom; keep in step with {@link #draw} (a widget row is a slider, a button or a row of
   * two). Controls: label, slider, row; Sound: label, 3 sliders; Screen: label, row, button, row, button; then the
   * Defaults / Done row.
   */
  static final int LABELS = 3;
  static final int WIDGET_ROWS = 10;
  /** The gap between the panel's bottom and the hint, and the least room kept free at the window's top and bottom. */
  private static final float HINT_GAP = 12f;
  static final float MARGIN = 0.025f;
  /** The panel never shrinks below this much of its normal size; under that the window is simply too small. */
  static final float MIN_SHRINK = 0.5f;
  private final AISlopTeroidsGame game;
  private Gui gui;
  private boolean done;

  SettingsState(AISlopTeroidsGame game) {
    this.game = game;
  }

  @Override
  public void enter(Engine engine) {
    this.gui = new Gui(engine.input());
    engine.captureMouse(false);
    engine.setClickCapturesMouse(() -> false); // clicks belong to the panel
  }

  @Override
  public void exit(Engine engine) {
    engine.setClickCapturesMouse(() -> true);
    this.game.saveOptions();
  }

  @Override
  public void update(Engine engine, double dt) {
    if (this.done || engine.input().wasActionPressed("options")) {
      engine.states().pop();
    }
  }

  /** Larger text than the engine's default, growing with the window; a solid panel and brighter section labels. */
  private static void style(Gui.Style style, float shrink) {
    final float z = Hud.zoom() * shrink;
    style.font = Hud.font(TEXT_SCALE * shrink);
    style.padding = PADDING * z;
    style.spacing = SPACING * z;
    style.scrollbar = 10f * z;
    style.panel[3] = 0.95f;
    style.dimText[0] = 0.85f;
    style.dimText[1] = 0.87f;
    style.dimText[2] = 0.92f;
  }

  @Override
  public boolean simulates() {
    return false;
  }

  @Override
  public void draw(Engine engine, UiCanvas ui, int width, int height) {
    Hud.screen(width, height);
    Hud.dim(ui, width, height, 0.55f);
    final var o = this.game.options();
    final var g = this.gui;
    final var layout = layout(height, Hud.zoom(), scale -> ui.lineHeight(Hud.font((float) scale), 1f));
    final float z = Hud.zoom() * layout.shrink();
    style(g.style, layout.shrink());
    final float panelWidth = PANEL_WIDTH * z;
    g.begin(ui, width, height, true);
    g.beginPanel("Options", (width - panelWidth) / 2f, layout.top(), panelWidth);
    g.label("Controls");
    o.mouseSensitivity = g.slider("Mouse sensitivity", o.mouseSensitivity, Options.MIN_SENSITIVITY,
        Options.MAX_SENSITIVITY);
    g.row(2);
    o.invertY = g.checkbox("Invert mouse Y", o.invertY);
    o.rumble = g.checkbox("Gamepad rumble", o.rumble);
    g.space(SECTION_GAP * z);
    g.label("Sound");
    o.masterVolume = g.slider("Volume", o.masterVolume, 0f, 1f);
    o.effectsVolume = g.slider("Effects", o.effectsVolume, 0f, 1f);
    o.ambienceVolume = g.slider("Ambience", o.ambienceVolume, 0f, 1f);
    g.space(SECTION_GAP * z);
    g.label("Screen");
    g.row(2);
    o.fullscreen = g.checkbox("Fullscreen", o.fullscreen);
    o.vsync = g.checkbox("VSync", o.vsync);
    if (g.button("Graphics quality: " + o.quality.label)) {
      o.quality = o.quality.next();
    }
    g.row(2);
    o.radar = g.checkbox("Show the radar", o.radar);
    if (g.button("View: " + o.view.label)) {
      o.view = o.view.next();
    }
    if (g.button("Threat warning: " + o.threatWarning.label)) {
      o.threatWarning = o.threatWarning.next();
    }
    g.space(BUTTONS_GAP * z);
    g.row(2);
    if (g.button("Defaults")) {
      final var defaults = new Options();
      defaults.fullscreen = o.fullscreen; // the window stays as it is
      defaults.vsync = o.vsync;
      defaults.difficulty = o.difficulty; // picked on the title screen, not here
      defaults.quality = o.quality; // the computer is the same
      this.game.replaceOptions(defaults);
    }
    if (g.button("Done")) {
      this.done = true;
    }
    g.endPanel();
    g.end();
    this.game.applyOptions(engine);
    Hud.centered(ui, "O or Done to close", width, layout.hintTop(), HINT_SCALE * layout.shrink(), 0.88f, 0.9f,
        0.95f, 1f);
  }

  /**
   * Where the panel and the hint go in a window {@code height} pixels high: the panel's top, the hint's top (below the
   * panel's real bottom), how much both are shrunk to fit a short window (1 = normal size) and the panel's height.
   */
  record Layout(float top, float hintTop, float shrink, float panelHeight) {
  }

  /**
   * The panel's height as {@link Gui} lays it out: a title bar, then each label and widget row followed by the
   * spacing, the section gaps, and padding at the bottom.
   */
  static float panelHeight(float lineHeight, float zoom) {
    final float padding = PADDING * zoom;
    final float spacing = SPACING * zoom;
    final float widget = lineHeight + 2f * padding;
    final float title = lineHeight + 2f * padding;
    return title + padding + LABELS * (lineHeight + spacing) + WIDGET_ROWS * (widget + spacing)
        + 2f * SECTION_GAP * zoom + BUTTONS_GAP * zoom + padding - spacing;
  }

  /**
   * The panel and the hint below it, together centred in the window with at least {@link #MARGIN} of it free at the
   * top and bottom. When they do not fit, text, padding and gaps shrink together (in steps, as fonts come in whole
   * pixel sizes) until they do. {@code lineHeight} gives the line height of text at a scale of {@link Hud#BASE_SIZE}
   * (at this {@code zoom}).
   */
  static Layout layout(int height, float zoom, DoubleUnaryOperator lineHeight) {
    final float margin = height * MARGIN;
    float shrink = 1f;
    while (true) {
      final float z = zoom * shrink;
      final float panel = panelHeight((float) lineHeight.applyAsDouble(TEXT_SCALE * shrink), z);
      final float gap = HINT_GAP * z;
      final float total = panel + gap + (float) lineHeight.applyAsDouble(HINT_SCALE * shrink);
      if (total <= height - 2f * margin || shrink <= MIN_SHRINK) {
        final float top = Math.max(margin, (height - total) / 2f);
        return new Layout(top, top + panel + gap, shrink, panel);
      }
      shrink = Math.max(MIN_SHRINK, shrink - 0.02f);
    }
  }
}
