package aislopteroids;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import aislopteroids.model.Threat;

/**
 * When to beep for things about to hit the ship: when a rock or shot becomes a threat that was not one before, at most
 * once every {@link #GAP} seconds. A new threat that comes during the gap is beeped for once it is over, if it is still
 * a threat then.
 */
final class ThreatWarning {
  /** The least time between two beeps, in seconds. */
  static final float GAP = 1f;

  /** The rocks and shots already warned of that are still threats. */
  private final Set<Object> known = new HashSet<>();
  private float quietUntil = Float.NEGATIVE_INFINITY;

  /** Takes the threats now ({@code time} in seconds); returns whether to beep. */
  boolean update(List<Threat> threats, float time) {
    final Set<Object> now = new HashSet<>();
    for (Threat t : threats) {
      now.add(t.source());
    }
    this.known.retainAll(now);
    if (this.known.containsAll(now) || time < this.quietUntil) {
      return false;
    }
    this.known.addAll(now);
    this.quietUntil = time + GAP;
    return true;
  }
}
