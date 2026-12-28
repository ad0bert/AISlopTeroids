package aislopteroids;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import engine.render.UiCanvas;
import engine.render.UiFont;

/**
 * Drawing helpers for the 2D overlay: shadowed text, the crosshair, the parts of markers (put together by
 * {@link Markers}), and score tables.
 *
 * <p>
 * Text sizes are given as a scale of {@link #BASE_SIZE} pixels in a window {@link #BASE_HEIGHT} pixels high, and grow
 * with the window ({@link #screen}), so text keeps its size on screen in fullscreen too. Every size gets a font
 * rasterized at that size, so glyphs stay sharp instead of being stretched from one small font.
 */
final class Hud {
  /** Text at scale 1 is this many pixels high in a window {@link #BASE_HEIGHT} pixels high. */
  static final int BASE_SIZE = 16;
  static final float BASE_HEIGHT = 720f;
  private static final Map<Integer, UiFont> FONTS = new HashMap<>();
  /** How much bigger than at {@link #BASE_HEIGHT} the overlay is drawn: set with {@link #screen} every frame. */
  private static float zoom = 1f;

  private Hud() {
  }

  /** Call at the start of drawing a screen: text and panels grow with the window's height (never shrink). */
  static void screen(int width, int height) {
    zoom = zoomFor(height);
  }

  static float zoomFor(int height) {
    return Math.max(1f, Math.min(3f, height / BASE_HEIGHT));
  }

  /** How much bigger than at {@link #BASE_HEIGHT} the overlay is now. */
  static float zoom() {
    return zoom;
  }

  /** The font for text at this scale: sans-serif at the pixel size it is shown at. */
  static UiFont font(float scale) {
    final int px = Math.max(8, Math.round(BASE_SIZE * scale * zoom));
    return FONTS.computeIfAbsent(px, size -> new UiFont("SansSerif", UiFont.PLAIN, size));
  }

  static float width(UiCanvas ui, String text, float scale) {
    return ui.textWidth(font(scale), text, 1f);
  }

  static float lineHeight(UiCanvas ui, float scale) {
    return ui.lineHeight(font(scale), 1f);
  }

  /** Text with a soft dark shadow below and to the right of it, so it reads on any background. */
  static void text(UiCanvas ui, String text, float x, float y, float scale, float r, float g, float b, float a) {
    final var font = font(scale);
    final float shadow = Math.max(1f, Math.round(font.size() / 11f));
    ui.drawText(font, text, x + shadow, y + shadow, 1f, 0f, 0f, 0f, 0.85f * a);
    ui.drawText(font, text, x, y, 1f, r, g, b, a);
  }

  static void centered(UiCanvas ui, String text, int width, float y, float scale, float r, float g, float b,
      float a) {
    text(ui, text, (width - width(ui, text, scale)) / 2f, y, scale, r, g, b, a);
  }

  /** A dark, see-through panel behind a block of text, so things moving behind it do not cut through the letters. */
  static void backing(UiCanvas ui, float x, float y, float w, float h) {
    backing(ui, x, y, w, h, 1f);
  }

  /** The dark panel as above, drawn {@code alpha} as strongly (for a marker that fades). */
  static void backing(UiCanvas ui, float x, float y, float w, float h, float alpha) {
    ui.drawRect(x, y, w, h, 0f, 0.01f, 0.03f, 0.65f * alpha);
  }

  /**
   * How far the backing of a marker label reaches beyond the label (and its pips) to the left and right, in pixels in a
   * window {@link #BASE_HEIGHT} high: {@link #labelPadX} is this as drawn now.
   */
  private static final float LABEL_PAD_X = 4f;
  /** How far the backing of a marker label reaches above and below the label, at zoom 1: {@link #labelPadY} now. */
  private static final float LABEL_PAD_Y = 2f;

  /** How far the backing of a marker label reaches to the left and right of it now: grows with the text. */
  static float labelPadX() {
    return LABEL_PAD_X * zoom;
  }

  /**
   * How far the backing of a marker label reaches above and below it now: grows with the text, so it stays at least as
   * big as the text's shadow offset ({@link #text}) at every zoom.
   */
  static float labelPadY() {
    return LABEL_PAD_Y * zoom;
  }

  /**
   * The dark backing of a marker label whose text ({@code labelWidth} wide, a line {@code h} high) starts at
   * {@code left, top} and is followed by {@code pips} pips: it covers the text and the pips with a small margin, so the
   * label reads over the bright cockpit dashboard too. Returns {left, top, width, height}.
   */
  static float[] labelBacking(float left, float top, float labelWidth, int pips, float h) {
    final float padX = labelPadX();
    final float padY = labelPadY();
    return new float[] { left - padX, top - padY, labelWidth + pipsWidth(pips) + 2f * padX, h + 2f * padY };
  }

  /** The crosshair in the middle: four bars, growing with the window like the text. */
  static void crosshair(UiCanvas ui, int width, int height) {
    final float cx = width / 2f;
    final float cy = height / 2f;
    final float inner = 3f * zoom; // from the middle to where a bar starts
    final float length = 7f * zoom;
    final float thick = 2f * zoom;
    final float outer = inner + length;
    ui.drawRect(cx - outer, cy - thick / 2f, length, thick, 0.6f, 1f, 0.8f, 0.85f);
    ui.drawRect(cx + inner, cy - thick / 2f, length, thick, 0.6f, 1f, 0.8f, 0.85f);
    ui.drawRect(cx - thick / 2f, cy - outer, thick, length, 0.6f, 1f, 0.8f, 0.85f);
    ui.drawRect(cx - thick / 2f, cy + inner, thick, length, 0.6f, 1f, 0.8f, 0.85f);
  }

  /** Where the line under the crosshair (the shield's countdown) starts: always clear of the crosshair's lower bar. */
  static float belowCrosshair(int height) {
    return height / 2f + 24f * zoom;
  }

  /**
   * The way to something ({@code toTarget}, in the world) as seen with the camera or ship rotation {@code view}: x to
   * the right, y up, -z ahead, whichever way the ship is turned (upside down or straight up too).
   */
  static Vector3f inView(Vector3f toTarget, Quaternionf view) {
    return view.transformInverse(new Vector3f(toTarget));
  }

  /**
   * Where a point in front of the camera (in camera space, looking along -z) is on the screen: x and y in pixels, or
   * null when it is not in front.
   */
  static float[] project(Vector3f local, int width, int height, float fovDegrees) {
    if (local.z >= -1e-4f) {
      return null;
    }
    final float tanHalf = (float) Math.tan(Math.toRadians(fovDegrees) / 2);
    final float aspect = (float) width / height;
    final float nx = local.x / -local.z / (tanHalf * aspect);
    final float ny = local.y / -local.z / tanHalf;
    return new float[] { (nx * 0.5f + 0.5f) * width, (0.5f - ny * 0.5f) * height };
  }

  /** Width of a score table column at scale 1 (in a window {@link #BASE_HEIGHT} high): rank, name, score, wave. */
  private static final float TABLE_WIDTH = 330f;

  /** Width of a score table column at this scale, as drawn now. */
  static float tableWidth(float scale) {
    return TABLE_WIDTH * scale * zoom;
  }

  /**
   * Rows {@code from} to {@code to} (exclusive) of a score table, one under the other, starting at the top left
   * {@code x, y}; the row {@code highlight} (or none, -1) stands out. Returns the y below the last row.
   */
  static float scoreRows(UiCanvas ui, List<HighScores.Entry> entries, int from, int to, int highlight, float x,
      float y, float scale) {
    final float u = scale * zoom; // the column positions grow with the text
    for (int i = from; i < to && i < entries.size(); i++) {
      final var e = entries.get(i);
      final boolean mine = i == highlight;
      final float r = mine ? 1f : 0.85f;
      final float g = mine ? 0.85f : 0.86f;
      final float b = mine ? 0.4f : 0.9f;
      final var rank = (i + 1) + ".";
      text(ui, rank, x + 34f * u - width(ui, rank, scale), y, scale, r, g, b, 1f);
      text(ui, e.name(), x + 44f * u, y, scale, r, g, b, 1f);
      final var score = Integer.toString(e.score());
      text(ui, score, x + 260f * u - width(ui, score, scale), y, scale, r, g, b, 1f);
      final var wave = e.wave() > 0 ? "w" + e.wave() : "";
      text(ui, wave, x + 272f * u, y, scale * 0.85f, r * 0.8f, g * 0.8f, b * 0.8f, 1f);
      y += lineHeight(ui, scale) + 3f * zoom;
    }
    return y;
  }

  static void dim(UiCanvas ui, int width, int height, float alpha) {
    ui.drawRect(0f, 0f, width, height, 0f, 0f, 0f, alpha);
  }

  /**
   * Where the arrow at the edge of the screen to something off screen (or behind) is: on a ring around the middle.
   * {@code toTarget} is the way from the camera to it, {@code view} the camera's rotation. Returns {x, y, dx, dy}: the
   * middle of its first dot, and the unit direction it points in.
   */
  static float[] arrowAt(int width, int height, Vector3f toTarget, Quaternionf view) {
    final var local = inView(toTarget, view);
    float dx = local.x;
    float dy = -local.y;
    final float len = (float) Math.sqrt(dx * dx + dy * dy);
    if (len < 1e-4f) {
      dx = 0f;
      dy = 1f;
    } else {
      dx /= len;
      dy /= len;
    }
    final float ring = Math.min(width, height) * 0.4f;
    return new float[] { width / 2f + dx * ring, height / 2f + dy * ring, dx, dy };
  }

  /** The short dotted arrow {@code at} a place from {@link #arrowAt}. */
  static void arrow(UiCanvas ui, float[] at, float r, float g, float b) {
    for (int i = 0; i < 4; i++) {
      final float t = i * 7f * zoom;
      final float size = (8f - i * 1.5f) * zoom;
      ui.drawRect(at[0] + at[2] * t - size / 2f, at[1] + at[3] * t - size / 2f, size, size, r, g, b, 0.9f);
    }
  }

  /**
   * A marker's label with its pips on its dark backing, which fills {@code box} (from {@link #labelBacking}).
   * {@code backing}: how strongly the backing is drawn, 1 for see-through as usual.
   */
  static void label(UiCanvas ui, float[] box, String label, int pips, float r, float g, float b, float alpha,
      float backing) {
    final float left = box[0] + labelPadX();
    final float top = box[1] + labelPadY();
    backing(ui, box[0], box[1], box[2], box[3], alpha * backing);
    text(ui, label, left, top, 1f, r, g, b, alpha);
    pips(ui, left + width(ui, label, 1f), top, lineHeight(ui, 1f), pips, r, g, b, alpha);
  }

  /**
   * The size of a pip (a small square after a label, e.g. one per hit an enemy still takes), in pixels in a window
   * {@link #BASE_HEIGHT} high: {@link #pip} is this as drawn now.
   */
  private static final float PIP = 6f;
  /** The space between pips, and between the label and the first pip, at zoom 1: {@link #pipGap} now. */
  private static final float PIP_GAP = 4f;

  /** The size of a pip now: grows with the label's text. */
  static float pip() {
    return PIP * zoom;
  }

  /** The space between pips (and before the first) now: grows with the label's text. */
  static float pipGap() {
    return PIP_GAP * zoom;
  }

  /** How far a pip's shadow lies below and to the right of it now: one pixel at zoom 1, growing with the pip. */
  static float pipShadow() {
    return Math.max(1f, Math.round(zoom));
  }

  /** How much wider {@code n} pips make a label (0 for none). */
  static float pipsWidth(int n) {
    return n <= 0 ? 0f : n * (pip() + pipGap());
  }

  /** {@code n} pips after a label that ends at {@code x}, on the line at {@code y} of {@code h} pixels. */
  private static void pips(UiCanvas ui, float x, float y, float h, int n, float r, float g, float b, float alpha) {
    final float size = pip();
    final float gap = pipGap();
    final float shadow = pipShadow();
    final float top = y + (h - size) / 2f;
    for (int i = 0; i < n; i++) {
      final float left = x + gap + i * (size + gap);
      ui.drawRect(left + shadow, top + shadow, size, size, 0f, 0f, 0f, 0.85f * alpha); // the shadow, as for text
      ui.drawRect(left, top, size, size, r, g, b, alpha);
    }
  }

  /**
   * How far the label of an edge arrow keeps from the middle of the arrow's first (biggest) dot, in pixels at zoom 1:
   * {@link #arrowGap} now.
   */
  private static final float ARROW_GAP = 10f;

  /** How far the label of an edge arrow keeps from the middle of its first dot now: grows with the dots. */
  static float arrowGap() {
    return ARROW_GAP * zoom;
  }

  /** The space between labels of edge arrows that make room for each other, in pixels at zoom 1. */
  private static final float ARROW_STACK_GAP = 2f;

  /**
   * Where the label ({@code w} by {@code h} pixels, backing included) of an edge arrow at {@code x, y} pointing along
   * the unit direction {@code dx, dy} goes: inwards from the arrow, so that the whole label stays on the inner side of
   * it and never covers the dots, whatever the direction. {@code k}: how many labels' depths further inwards than usual (0
   * for its usual place), with a small space between them. Returns {left, top, width, height}.
   */
  static float[] arrowLabel(float x, float y, float dx, float dy, float w, float h, int k) {
    // the label's extent along the arrow's direction: half of it plus the gap keeps it clear of the dots
    final float depth = Math.abs(dx) * w + Math.abs(dy) * h;
    final float back = depth / 2f + arrowGap() + k * (depth + ARROW_STACK_GAP * zoom);
    return new float[] { x - dx * back - w / 2f, y - dy * back - h / 2f, w, h };
  }

  /**
   * How far below the brackets their label starts, in pixels at zoom 1: more than {@link #LABEL_PAD_Y}, so the label's
   * backing does not cover them. {@link #labelGap} is this as drawn now.
   */
  private static final float LABEL_GAP = 4f;

  /** How far below the brackets their label starts now: grows with the backing's padding, so it stays clear of them. */
  static float labelGap() {
    return LABEL_GAP * zoom;
  }

  /**
   * Where the brackets around something {@code toTarget} away are, seen with the camera's rotation {@code view}:
   * {x, y, half size}, or null if it is not on screen (or too close to its edge).
   */
  static float[] bracketsAt(int width, int height, Vector3f toTarget, Quaternionf view, float fovDegrees) {
    final var local = inView(toTarget, view);
    if (local.z >= 0f) {
      return null;
    }
    final float tanHalf = (float) Math.tan(Math.toRadians(fovDegrees) / 2);
    final float aspect = (float) width / height;
    final float nx = local.x / -local.z / (tanHalf * aspect);
    final float ny = local.y / -local.z / tanHalf;
    if (Math.abs(nx) >= 0.95f || Math.abs(ny) >= 0.9f) {
      return null;
    }
    return new float[] { (nx * 0.5f + 0.5f) * width, (0.5f - ny * 0.5f) * height, bracketsHalfSize(local.length()) };
  }

  /** The brackets {@code at} a place from {@link #bracketsAt}, drawn {@code alpha} as strongly. */
  static void brackets(UiCanvas ui, float[] at, float r, float g, float b, float alpha) {
    final float x = at[0];
    final float y = at[1];
    final float s = at[2];
    corner(ui, x - s, y - s, 1, 1, r, g, b, alpha);
    corner(ui, x + s, y - s, -1, 1, r, g, b, alpha);
    corner(ui, x - s, y + s, 1, -1, r, g, b, alpha);
    corner(ui, x + s, y + s, -1, -1, r, g, b, alpha);
  }

  /**
   * Half the size of the brackets around something {@code distance} away, now: smaller the further away, between a
   * minimum and a maximum. All of it grows with the window, as the thing in the brackets does.
   */
  static float bracketsHalfSize(float distance) {
    return Math.max(14f, Math.min(60f, 1200f / distance)) * zoom;
  }

  /**
   * The usual place of the label ({@code w} wide with {@code pips} pips, a line {@code h} high) of brackets of half
   * size {@code s} around {@code x, y}, on a screen {@code width} by {@code height} pixels: centred below the brackets, moved
   * sideways just enough that it and its backing stay on screen, and above the brackets when below would reach past the
   * bottom edge. Returns {left, top} of the text.
   */
  static float[] bracketsLabel(float x, float y, float s, float w, int pips, float h, int width, int height) {
    final float full = w + pipsWidth(pips);
    float left = x - full / 2f;
    // sideways onto the screen, backing included (a label wider than the screen keeps its start visible)
    left = Math.min(left, width - labelPadX() - full);
    left = Math.max(left, labelPadX());
    float top = y + s + labelGap();
    if (top + h + labelPadY() > height) {
      // above the brackets, which start at y - s: the backing ends labelGap() - labelPadY() above them
      top = y - s - labelGap() - h;
    }
    return new float[] { left, top };
  }

  private static void corner(UiCanvas ui, float x, float y, int sx, int sy, float r, float g, float b, float alpha) {
    final float length = 10f * zoom;
    final float thick = 2f * zoom;
    ui.drawRect(sx > 0 ? x : x - length, sy > 0 ? y : y - thick, length, thick, r, g, b, 0.9f * alpha);
    ui.drawRect(sx > 0 ? x : x - thick, sy > 0 ? y : y - length, thick, length, r, g, b, 0.9f * alpha);
  }
}
