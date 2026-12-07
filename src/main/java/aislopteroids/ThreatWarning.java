package aislopteroids;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import aislopteroids.model.Threat;

/**
 * When to beep for things about to hit the ship: when a rock or shot becomes a threat that was not one before, at most
 * once every {@link #GAP} seconds. A new threat that comes during the gap is beeped for once it is over, if it is still
 * a threat then. What the player gets warned with is their choice in the options ({@link Mode}).
 */
final class ThreatWarning {
  /** How the player is warned: markers on screen and on the radar, and a beep; only the beep; or not at all. */
  enum Mode {
    MARKERS_AND_SOUND("Markers and sound"),
    SOUND_ONLY("Sound only"),
    OFF("Off");

    final String label;

    Mode(String label) {
      this.label = label;
    }

    /** Whether threats are marked on screen and on the radar. */
    boolean markers() {
      return this == MARKERS_AND_SOUND;
    }

    /** Whether the warning beeps. */
    boolean beeps() {
      return this != OFF;
    }

    /** The next mode, round from the last to the first. */
    Mode next() {
      return values()[(ordinal() + 1) % values().length];
    }

    /** The mode with this name (as {@link #name()}); markers and sound for a missing or unknown one. */
    static Mode parse(String name) {
      for (Mode m : values()) {
        if (m.name().equalsIgnoreCase(name)) {
          return m;
        }
      }
      return MARKERS_AND_SOUND;
    }
  }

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
