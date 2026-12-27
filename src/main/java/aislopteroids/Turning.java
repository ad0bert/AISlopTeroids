package aislopteroids;

import java.util.concurrent.atomic.AtomicBoolean;

import org.joml.Quaternionf;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The ship's turn, with inertia: the mouse and stick say how far the player wants to turn about the ship's own up axis
 * (yaw) and its own right axis (pitch), and the ship turns that far as if its steering thrusters first speed the turn
 * up and then brake it, so it lags a little behind and settles without overshooting (a critically damped spring, one
 * per axis). The ship's {@link #orientation} is a rotation, not angles: there is no up or down limit, the ship loops
 * all the way round, and the input is always relative to the ship, however it is turned. Angles in degrees.
 */
final class Turning {
  private static final Logger log = LoggerFactory.getLogger(Turning.class);
  /** Debug only: {@code -Daislopteroids.startPitch=<degrees>} starts the first ship pitched (smoke screenshots). */
  static final String START_PITCH = "aislopteroids.startPitch";
  private static final AtomicBoolean badStartPitchLogged = new AtomicBoolean();
  /** How quickly the ship follows, per second: it is most of the way there after about 3 / this seconds. */
  static final float RESPONSE = 9f;

  /** How far the ship still has to turn to point where the player wants: about its up and its right axis. */
  float yawAhead;
  float pitchAhead;
  /** Where the ship points now (the camera's rotation: it looks along its -z, with its +y up and +x right). */
  final Quaternionf orientation = new Quaternionf();
  /**
   * How fast it turns about its own up axis (to the left) and right axis (upwards), degrees per second, and how fast
   * that changes (the thrusters' work), per second squared.
   */
  float yawSpeed;
  float pitchSpeed;
  float yawAcceleration;
  float pitchAcceleration;

  /** Turns the wanted direction by this much (from the mouse or stick), about the ship's own axes; no limit. */
  void look(float yawDegrees, float pitchDegrees) {
    this.yawAhead += yawDegrees;
    this.pitchAhead += pitchDegrees;
  }

  /** Turns the ship towards the wanted direction for {@code dt} seconds. */
  void step(float dt) {
    final float k = RESPONSE;
    this.yawAcceleration = k * k * this.yawAhead - 2f * k * this.yawSpeed;
    this.pitchAcceleration = k * k * this.pitchAhead - 2f * k * this.pitchSpeed;
    this.yawSpeed += this.yawAcceleration * dt;
    this.pitchSpeed += this.pitchAcceleration * dt;
    final float yaw = this.yawSpeed * dt;
    final float pitch = this.pitchSpeed * dt;
    this.yawAhead -= yaw;
    this.pitchAhead -= pitch;
    final float angle = (float) Math.hypot(yaw, pitch);
    if (angle > 1e-6f) {
      // about the ship's own axes: JOML's rotate* multiply on the right, in the rotation's local frame
      this.orientation.rotateAxis((float) Math.toRadians(angle), pitch / angle, yaw / angle, 0f).normalize();
    }
  }

  /** Points the ship this many degrees about its own right axis from level (positive: nose up), at rest. */
  void startPitched(float degrees) {
    this.orientation.rotationX((float) Math.toRadians(degrees));
  }

  /**
   * The start pitch from {@link #START_PITCH}, in degrees: 0 (level, as without it) when the value is absent, empty or
   * not a finite number; a bad value is logged once.
   */
  static float startPitch(String value) {
    if (value == null || value.isBlank()) {
      return 0f;
    }
    try {
      final float degrees = Float.parseFloat(value.trim());
      if (Float.isFinite(degrees)) {
        return degrees;
      }
    } catch (NumberFormatException e) {
      // logged below
    }
    if (badStartPitchLogged.compareAndSet(false, true)) {
      log.warn("-D{}={} is not a number of degrees; starting level", START_PITCH, value);
    }
    return 0f;
  }
}
