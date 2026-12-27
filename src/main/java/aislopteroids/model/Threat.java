package aislopteroids.model;

import org.joml.Vector3f;

/**
 * A rock or an enemy shot that will touch the ship, its shield down, within a while if everything keeps its current
 * velocity (see {@link World#threats}). Exactly one of {@code rock} and {@code shot} is set.
 *
 * @param offset the way from the ship to the copy of it that is on course to hit, through the arena's walls if that is
 *          the one; it may be longer than the way to its nearest copy
 * @param seconds how long until it touches the ship (0 if it already does), at the earliest when the shield has run out
 */
public record Threat(Asteroid rock, Bullet shot, Vector3f offset, float seconds) {
  /** The rock or the shot. */
  public Object source() {
    return this.rock != null ? this.rock : this.shot;
  }

  public boolean isShot() {
    return this.shot != null;
  }
}
