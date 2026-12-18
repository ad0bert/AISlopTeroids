package aislopteroids.model;

import org.joml.Vector3f;

/** Things that happened in a step, for sounds, effects and messages. Positions are copies. */
public sealed interface GameEvent {
  record WaveStarted(int wave) implements GameEvent {
  }

  record Shot(Vector3f position) implements GameEvent {
  }

  record BossShot(Vector3f position) implements GameEvent {
  }

  /** Also how the rock was moving: its pieces fly on with it. */
  record AsteroidDestroyed(Vector3f position, Asteroid.Size size, Vector3f velocity) implements GameEvent {
  }

  /** Two rocks bounced off each other, here; {@code strength} is from 0 (a graze) to 1 (head-on at full speed). */
  record AsteroidsBumped(Vector3f position, float strength) implements GameEvent {
  }

  /** Fire was held with the gun's battery flat: nothing came out. */
  record BatteryEmpty() implements GameEvent {
  }

  record BossAppeared(Vector3f position, Boss.Kind kind) implements GameEvent {
  }

  record BossHit(Vector3f position) implements GameEvent {
  }

  record BossDestroyed(Vector3f position, Boss.Kind kind, int points, Vector3f velocity) implements GameEvent {
  }

  /**
   * The enemy ship of this kind has {@link World#LEAVING_WARNING} seconds left before it leaves (or less, if it came
   * for a shorter stay). Once per visit; none if it is destroyed first, or while the player's ship is lost.
   */
  record BossLeaving(Boss.Kind kind) implements GameEvent {
  }

  /** The enemy ship of this kind left the arena: its time was up. */
  record BossLeft(Boss.Kind kind) implements GameEvent {
  }

  /** The ship was lost, here, to {@code cause}. */
  record ShipDestroyed(Vector3f position, Cause cause) implements GameEvent {
  }

  /** What destroyed the ship, with how to tell the player ("SHIP LOST: " + text, upper case on the HUD). */
  enum Cause {
    ROCK("hit by a rock"), ENEMY_SHOT("shot by the enemy ship"), ENEMY_SHIP("rammed the enemy ship"),
    SCOUT_SHOT("shot by the scout"), SCOUT("rammed the scout");

    public final String text;

    Cause(String text) {
      this.text = text;
    }

    /** The shot of an enemy ship of this kind. */
    public static Cause shotBy(Boss.Kind kind) {
      return kind == Boss.Kind.SCOUT ? SCOUT_SHOT : ENEMY_SHOT;
    }

    /** Flying into an enemy ship of this kind. */
    public static Cause rammed(Boss.Kind kind) {
      return kind == Boss.Kind.SCOUT ? SCOUT : ENEMY_SHIP;
    }
  }

  record ShipRespawned() implements GameEvent {
  }

  /** The ship's shield ran out while it was alive: from now on it can be hit. Once per ship, none for no shield. */
  record ShieldDown() implements GameEvent {
  }

  /** The score passed another {@code ship.extraLifeEvery} points. */
  record ExtraLife(int lives) implements GameEvent {
  }

  /** The ship jumped through hyperspace. */
  record Hyperspace(Vector3f from, Vector3f to) implements GameEvent {
  }

  record GameOver(int score) implements GameEvent {
  }
}
