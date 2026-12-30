package aislopteroids;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import engine.render.UiCanvas;

/** Draws a marker that is alone on the screen. */
final class OneMarker {
  private OneMarker() {
  }

  static boolean brackets(UiCanvas ui, int width, int height, Vector3f toTarget, Quaternionf view, float fovDegrees,
      String label, int pips, float r, float g, float b, float alpha) {
    final var markers = new Markers();
    final boolean seen = markers.brackets(ui, width, height, toTarget, view, fovDegrees,
        tag(label, pips, r, g, b, alpha));
    markers.draw(ui, 0f);
    return seen;
  }

  static void arrow(UiCanvas ui, int width, int height, Vector3f toTarget, Quaternionf view, String label, int pips,
      float r, float g, float b) {
    final var markers = new Markers();
    markers.arrow(ui, width, height, toTarget, view, tag(label, pips, r, g, b, 1f));
    markers.draw(ui, 0f);
  }

  private static Markers.Tag tag(String label, int pips, float r, float g, float b, float alpha) {
    return new Markers.Tag(label, Markers.Kind.ENEMY, 0f, label, pips, new float[] { r, g, b }, alpha);
  }
}
