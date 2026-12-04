package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import aislopteroids.model.Asteroid;
import aislopteroids.model.Threat;

class ThreatWarningTest {
  private static Threat rock(Asteroid a) {
    return new Threat(a, null, new Vector3f(), 1f);
  }

  @Test
  void beepsForNewThreatsAtMostOnceASecond() {
    final var warning = new ThreatWarning();
    final var a = rock(new Asteroid(Asteroid.Size.BIG));
    final var b = rock(new Asteroid(Asteroid.Size.SMALL));
    assertFalse(warning.update(List.of(), 0f), "nothing about to hit");
    assertTrue(warning.update(List.of(a), 0.1f), "a new threat");
    assertFalse(warning.update(List.of(a), 0.2f), "the same one again");
    assertFalse(warning.update(List.of(a), 2f), "still the same one, later");
    assertTrue(warning.update(List.of(a, b), 2.5f), "another one");
    final var c = rock(new Asteroid(Asteroid.Size.SMALL));
    assertFalse(warning.update(List.of(a, b, c), 3f), "within a second of the last beep");
    assertTrue(warning.update(List.of(a, b, c), 3.6f), "once the second is over, for the one that came meanwhile");
    assertFalse(warning.update(List.of(a, b, c), 4.8f));

    // one that stops being a threat and becomes one again is new again
    assertFalse(warning.update(List.of(b, c), 5f));
    assertTrue(warning.update(List.of(a, b, c), 6f));
  }
}
