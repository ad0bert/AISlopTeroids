package aislopteroids;

import java.util.HashMap;
import java.util.Map;
import java.util.function.DoubleUnaryOperator;

import engine.core.Engine;
import engine.core.GameState;
import engine.input.InputState;
import engine.render.UiCanvas;
import engine.render.UiFont;
import engine.ui.Clipboard;
import engine.ui.Gui;

/**
 * The options panel, opened with O from the title screen or the pause menu: mouse sensitivity, inverted look, gamepad
 * rumble, volumes,
 * fullscreen, vsync, graphics quality, the radar, the threat warning and the view. Changes take effect at once and are saved when the
 * panel closes (Done, or O again).
 */
final class SettingsState implements GameState {
  /** The panel's width in a window {@link Hud#BASE_HEIGHT} high; it grows with the window, as the text does. */
  static final float PANEL_WIDTH = 420f;
  /** The panel's text size, as a scale of {@link Hud#BASE_SIZE}. */
  static final float TEXT_SCALE = 1.15f;
  /** The size of the "O or Done to close" hint under the panel, as a scale of {@link Hud#BASE_SIZE}. */
  static final float HINT_SCALE = 1.1f;
  /** The hint's text. */
  static final String HINT = "O or Done to close";
  /**
   * The room between the hint's letters and the edges of the dark box behind it (sideways, up and down), in a window
   * {@link Hud#BASE_HEIGHT} high. Up and down it stays well inside {@link #HINT_GAP}, so the box never touches the
   * panel.
   */
  static final float HINT_PAD_X = 12f;
  static final float HINT_PAD_Y = 3f;
  /** Padding inside the panel's widgets and between them, in a window {@link Hud#BASE_HEIGHT} high. */
  static final float PADDING = 7f;
  static final float SPACING = 5f;
  /** The gap before each section label ("Sound", "Screen") and before the Defaults / Done row. */
  private static final float SECTION_GAP = 6f;
  private static final float BUTTONS_GAP = 10f;
  /** The panel's title; {@link Gui#panelHeight(String)} knows the panel by it. */
  static final String TITLE = "Options";
  /** The gap between the panel's bottom and the hint, and the least room kept free at the window's top and bottom. */
  private static final float HINT_GAP = 12f;
  static final float MARGIN = 0.025f;
  /** The panel never shrinks below this much of its normal size; under that the window is simply too small. */
  static final float MIN_SHRINK = 0.5f;
  private final AISlopTeroidsGame game;
  private Gui gui;
  /** Lays the panel out without drawing it or reacting to input, to learn its height before it is placed. */
  private final Gui measuring = new Gui(new InputState(), Clipboard.inMemory());
  /** The panel's measured heights at each shrink (by {@link #shrinkKey}) in a window {@link #heightsFor} high. */
  private final Map<Integer, Float> heights = new HashMap<>();
  private int heightsFor = -1;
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
  static void style(Gui.Style style, float shrink) {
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

  /** What was clicked in the panel this frame. */
  enum Click {
    NONE, DEFAULTS, DONE
  }

  /** The panel's content, between {@link Gui#beginPanel} and {@link Gui#endPanel}; {@code z} is the zoom it is drawn at. */
  @FunctionalInterface
  interface Rows {
    Click draw(Gui g, float z);
  }

  @Override
  public void draw(Engine engine, UiCanvas ui, int width, int height) {
    Hud.screen(width, height);
    Hud.dim(ui, width, height, 0.55f);
    final var o = this.game.options();
    final var g = this.gui;
    if (height != this.heightsFor) {
      this.heights.clear();
      this.heightsFor = height;
    }
    final var layout = layout(height, Hud.zoom(), scale -> ui.lineHeight(Hud.font((float) scale), 1f),
        shrink -> this.heights.computeIfAbsent(shrinkKey(shrink),
            key -> measure(this.measuring, ui, width, height, (float) shrink,
                (mg, mz) -> rows(mg, new Options(), mz)))); // the values do not change the height
    final float z = Hud.zoom() * layout.shrink();
    style(g.style, layout.shrink());
    final float panelWidth = PANEL_WIDTH * z;
    g.begin(ui, width, height, true);
    g.beginPanel(TITLE, (width - panelWidth) / 2f, layout.top(), panelWidth);
    final var click = rows(g, o, z);
    g.endPanel();
    g.end();
    if (click == Click.DEFAULTS) {
      final var defaults = new Options();
      defaults.fullscreen = o.fullscreen; // the window stays as it is
      defaults.vsync = o.vsync;
      defaults.difficulty = o.difficulty; // picked on the title screen, not here
      defaults.quality = o.quality; // the computer is the same
      this.game.replaceOptions(defaults);
    } else if (click == Click.DONE) {
      this.done = true;
    }
    this.game.applyOptions(engine);
    final float hintScale = HINT_SCALE * layout.shrink();
    final var box = hintBox(width, layout.hintTop(), Hud.width(ui, HINT, hintScale), Hud.lineHeight(ui, hintScale), z);
    final var panel = g.style.panel; // the panel's own colour, so the title screen does not show through the letters
    ui.drawRect(box[0], box[1], box[2], box[3], panel[0], panel[1], panel[2], panel[3]);
    Hud.centered(ui, HINT, width, layout.hintTop(), hintScale, 0.88f, 0.9f, 0.95f, 1f);
  }

  /** The panel's widgets, editing {@code o}: Controls, Sound, Screen, then the Defaults / Done row. */
  static Click rows(Gui g, Options o, float z) {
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
    var click = Click.NONE;
    if (g.button("Defaults")) {
      click = Click.DEFAULTS;
    }
    if (g.button("Done")) {
      click = Click.DONE;
    }
    return click;
  }

  /**
   * The dark box behind the hint (x, y, width, height): the hint's text ({@code textWidth} by {@code lineHeight},
   * centred in a window {@code width} pixels wide, its top at {@code hintTop}) with {@link #HINT_PAD_X} and
   * {@link #HINT_PAD_Y} round it at zoom {@code z}.
   */
  static float[] hintBox(int width, float hintTop, float textWidth, float lineHeight, float z) {
    final float padX = HINT_PAD_X * z;
    final float padY = HINT_PAD_Y * z;
    return new float[] { (width - textWidth) / 2f - padX, hintTop - padY, textWidth + 2f * padX,
        lineHeight + 2f * padY };
  }

  /** Shrinks come in steps of 0.02 (see {@link #layout}); this names the step. */
  static int shrinkKey(double shrink) {
    return (int) Math.round(shrink * 1000.0);
  }

  /**
   * The panel's height at this {@code shrink} in a window {@code height} pixels high, as {@link Gui#panelHeight}
   * reports it after laying {@code rows} out with {@code measuring}, a non-interactive Gui, on a canvas that only
   * measures text through {@code ui} and draws nothing. {@link Hud#screen} must have been called for this window.
   */
  static float measure(Gui measuring, UiCanvas ui, int width, int height, float shrink, Rows rows) {
    final float z = Hud.zoom() * shrink;
    style(measuring.style, shrink);
    measuring.begin(new MeasuringCanvas(ui), width, height, false);
    measuring.beginPanel(TITLE, 0f, 0f, PANEL_WIDTH * z);
    rows.draw(measuring, z);
    measuring.endPanel();
    measuring.end();
    return measuring.panelHeight(TITLE);
  }

  /** Measures text like the canvas it wraps, but draws nothing. */
  private record MeasuringCanvas(UiCanvas ui) implements UiCanvas {
    @Override
    public void drawRect(float x, float y, float w, float h, float r, float g, float b, float a) {
    }

    @Override
    public void drawText(UiFont font, String text, float x, float y, float scale, float r, float g, float b,
        float a) {
    }

    @Override
    public float textWidth(UiFont font, String text, float scale) {
      return this.ui.textWidth(font, text, scale);
    }

    @Override
    public float lineHeight(UiFont font, float scale) {
      return this.ui.lineHeight(font, scale);
    }
  }

  /**
   * Where the panel and the hint go in a window {@code height} pixels high: the panel's top, the hint's top (below the
   * panel's real bottom), how much both are shrunk to fit a short window (1 = normal size) and the panel's height.
   */
  record Layout(float top, float hintTop, float shrink, float panelHeight) {
  }

  /**
   * The panel and the hint below it, together centred in the window with at least {@link #MARGIN} of it free at the
   * top and bottom. When they do not fit, text, padding and gaps shrink together (in steps, as fonts come in whole
   * pixel sizes) until they do. {@code lineHeight} gives the line height of text at a scale of {@link Hud#BASE_SIZE}
   * (at this {@code zoom}); {@code panelHeight} gives the panel's height at a shrink, as {@link #measure} finds it.
   */
  static Layout layout(int height, float zoom, DoubleUnaryOperator lineHeight, DoubleUnaryOperator panelHeight) {
    final float margin = height * MARGIN;
    float shrink = 1f;
    while (true) {
      final float z = zoom * shrink;
      final float panel = (float) panelHeight.applyAsDouble(shrink);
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
