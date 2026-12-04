package aislopteroids.model;

import org.joml.Vector3f;

/** A shot from the player's ship or from the boss; it flies straight until it hits something or runs out. */
public final class Bullet {
  public final boolean fromBoss;
  /** The kind of enemy ship that fired it, or null for the player's. */
  public final Boss.Kind shooter;
  public final Vector3f position = new Vector3f();
  public final Vector3f velocity = new Vector3f();
  public float timeLeft;
  /** Whether a scout has already had its one chance to see this shot coming. */
  public boolean dodgeRolled;

  /** A shot fired by an enemy ship of this kind, or by the player for null. */
  public Bullet(Boss.Kind shooter) {
    this.shooter = shooter;
    this.fromBoss = shooter != null;
  }
}
