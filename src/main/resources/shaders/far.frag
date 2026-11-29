#version 330 core

// The standard material on a see-through surface that fades out with the distance from the camera. The arena wraps
// around and its copies are drawn beyond the walls: far away things come out of the distance instead of popping up.
// Things are drawn with it only near and in the fade (Art.far, WorldView); closer, they are opaque as usual.
//
// uFarFade (a shader global, set by WorldView): x where the fade starts, y where nothing is left (metres).

#include "lib/surface.glsl"

uniform vec2 uFarFade;

void main() {
  Surface s = standardSurface();
  float keep = 1.0;
  if (uFarFade.y > uFarFade.x) {
    keep = 1.0 - smoothstep(uFarFade.x, uFarFade.y, distance(vWorldPos, uCameraPos));
  }
  if (keep <= 0.0) {
    discard;
  }
  if (s.unlit) {
    writeColor(s.albedo, s.alpha * keep);
    return;
  }
  vec3 lit = lighting(s);
  if (s.glass) {
    // as shade() does for glass (all of its own light, coverage rising edge-on), then all of it fades
    float coverage = s.alpha + (1.0 - s.alpha) * pow(1.0 - max(dot(s.normal, viewDirection()), 0.0), 5.0);
    float a = max(coverage, 0.02);
    writeColor(lit / a, a * keep);
    return;
  }
  writeColor(lit, s.alpha * keep);
}
