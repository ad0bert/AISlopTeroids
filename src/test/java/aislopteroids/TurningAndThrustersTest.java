package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class TurningAndThrustersTest {
  private static final float STEP = 1f / 60f;

  @Test
  void theShipTurnsAfterTheMouseAndSettlesWithoutOvershooting() {
    final var turn = new Turning();
    turn.look(30f, -10f);
    turn.step(STEP);
    final float first = 30f - turn.yawAhead;
    assertTrue(first > 0f && first < 5f, "it starts turning, but lags behind: " + first);
    assertTrue(turn.yawAcceleration > 0f, "the thrusters speed the turn up");
    boolean braked = false;
    for (int i = 0; i < 120; i++) {
      turn.step(STEP);
      braked |= turn.yawAcceleration < 0f;
      assertTrue(turn.yawAhead >= -1e-3f, "no overshoot: " + turn.yawAhead);
      assertTrue(turn.pitchAhead <= 1e-3f, "no overshoot: " + turn.pitchAhead);
    }
    assertTrue(braked, "and then brake it");
    assertEquals(0f, turn.yawAhead, 0.05f, "two seconds later it points where the player looks");
    assertEquals(0f, turn.pitchAhead, 0.05f);
    final var wanted = new Quaternionf().rotateY((float) Math.toRadians(30)).rotateX((float) Math.toRadians(-10));
    assertTrue(degrees(forward(turn), wanted.transform(new Vector3f(0f, 0f, -1f))) < 1f,
        "about where 30 degrees left and 10 down is: " + forward(turn));
  }

  @Test
  void pullingTheMouseUpLoopsTheShipAllTheWayRound() {
    final var options = new Options();
    final var turn = new Turning();
    float highest = 0f;
    float lowest = 0f;
    boolean upsideDown = false;
    // the mouse moves 3 degrees up a frame for two seconds: 360 degrees, a whole loop
    for (int i = 0; i < 120; i++) {
      turn.look(0f, 3f);
      turn.step(STEP);
      if (i > 10) {
        assertTrue(turn.pitchSpeed > 100f, "it keeps turning, nothing stops it: " + turn.pitchSpeed);
      }
      highest = Math.max(highest, forward(turn).y);
      lowest = Math.min(lowest, forward(turn).y);
      upsideDown |= up(turn).y < -0.99f;
    }
    settle(turn);
    assertTrue(highest > 0.999f, "it passes straight up: " + highest);
    assertTrue(upsideDown, "goes on over the top, upside down");
    assertTrue(lowest < -0.999f, "and straight down: " + lowest);
    assertTrue(degrees(forward(turn), new Vector3f(0f, 0f, -1f)) < 0.5f, "back where it started " + forward(turn));
    assertTrue(degrees(up(turn), new Vector3f(0f, 1f, 0f)) < 0.5f, "the right way up again " + up(turn));

    // the mouse pulled down by more than a turn loops the other way, with the sensitivity it is set to
    options.mouseSensitivity = 0.5f;
    lowest = 0f;
    for (int i = 0; i < 100; i++) {
      turn.look(0f, options.pitchFor(10)); // 5 degrees down a frame: 500 degrees
      turn.step(STEP);
      lowest = Math.min(lowest, forward(turn).y);
    }
    settle(turn);
    assertTrue(lowest < -0.999f, "it passes straight down: " + lowest);
    final var expected = new Quaternionf().rotateX((float) Math.toRadians(-140));
    assertTrue(degrees(forward(turn), expected.transform(new Vector3f(0f, 0f, -1f))) < 0.5f,
        "500 degrees down is 140 degrees down: " + forward(turn));
  }

  @Test
  void pointingStraightUpTheMouseSidewaysStillTurnsTheShip() {
    final var turn = new Turning();
    turn.look(0f, 90f);
    settle(turn);
    assertTrue(forward(turn).y > 0.9999f, "straight up: " + forward(turn));
    final var upBefore = up(turn);
    turn.look(new Options().yawFor(10), 0f); // the mouse to the right
    for (int i = 0; i < 120; i++) {
      turn.step(STEP);
      assertTrue(degrees(up(turn), upBefore) < 0.01f, "it turns about its own up axis, no roll or flip");
    }
    final var f = forward(turn);
    final float turned = degrees(f, new Vector3f(0f, 1f, 0f));
    assertEquals(Math.abs(new Options().yawFor(10)), turned, 0.1f, "the nose turns, not just the view: " + f);
    assertTrue(f.x > 0f, "to the right: " + f);
  }

  @Test
  void upsideDownTheMouseStillTurnsTheViewAsSeenFromTheShip() {
    final var options = new Options();
    final var turn = new Turning();
    turn.look(0f, 180f); // half a loop
    settle(turn);
    assertTrue(up(turn).y < -0.9999f, "upside down: " + up(turn));
    final var ahead = new Vector3f(forward(turn)).mul(100f);

    turn.look(options.yawFor(10), 0f); // the mouse to the right
    settle(turn);
    final var seen = Hud.inView(ahead, turn.orientation);
    assertTrue(seen.x < -1f, "what was ahead moved to the left on screen: the view turned right " + seen);
    assertTrue(Math.abs(seen.y) < 1e-2f, "not up or down " + seen);

    // the mouse up (screen y smaller) turns the nose towards the ship's own up, inverted towards its down
    for (boolean invert : new boolean[] { false, true }) {
      options.invertY = invert;
      final var before = forward(turn);
      final var shipUp = up(turn);
      turn.look(0f, options.pitchFor(-10));
      settle(turn);
      final float towardsUp = new Vector3f(forward(turn)).sub(before).dot(shipUp);
      assertTrue(invert ? towardsUp < -1e-3f : towardsUp > 1e-3f, "invert " + invert + ": " + towardsUp);
      assertEquals(options.mouseSensitivity * 10f, degrees(forward(turn), before), 0.1f, "by the sensitivity");
    }
  }

  @Test
  void theThrustersPuffForTheTurnTheShipMakes() {
    final var turn = new Turning();
    turn.look(0f, 20f); // up
    turn.step(STEP);
    turn.step(STEP);
    for (int i = 0; i < 4; i++) {
      final float s = Exhaust.thrusterStrength(i, -turn.yawSpeed / Exhaust.FULL_TURN,
          turn.pitchSpeed / Exhaust.FULL_TURN);
      assertEquals(Art.WING_Y[i] < 0, s > 0f, "turning up fires the lower ones: thruster " + i);
    }
    final var side = new Turning();
    side.look(new Options().yawFor(10), 0f); // right
    side.step(STEP);
    side.step(STEP);
    for (int i = 0; i < 4; i++) {
      final float s = Exhaust.thrusterStrength(i, -side.yawSpeed / Exhaust.FULL_TURN,
          side.pitchSpeed / Exhaust.FULL_TURN);
      assertEquals(Art.WING_X[i] < 0, s > 0f, "turning right fires the left wing's: thruster " + i);
    }
  }

  @Test
  void theRadarAndMarkersFollowTheShipStraightUpAndUpsideDown() {
    final var turn = new Turning();
    turn.look(0f, 90f);
    settle(turn);
    // straight up: a rock high above is straight ahead, in the middle of the screen and at the top of the radar
    final var above = new Vector3f(0f, 50f, 0f);
    final var blip = Radar.project(above, turn.orientation, 100f);
    assertEquals(0.5f, blip.y(), 1e-3f);
    assertEquals(0f, blip.x(), 1e-3f);
    final var s = Hud.project(Hud.inView(above, turn.orientation), 1280, 720, 75f);
    assertEquals(640f, s[0], 0.5f);
    assertEquals(360f, s[1], 0.5f);

    turn.look(0f, 90f);
    settle(turn);
    // upside down (looking back along +z): what is below in the world is above the ship's wings
    final var below = Radar.project(new Vector3f(0f, -40f, 0f), turn.orientation, 100f);
    assertEquals(0.4f, below.height(), 1e-3f);
    final var behindTheStart = Radar.project(new Vector3f(0f, 0f, 50f), turn.orientation, 100f);
    assertEquals(0.5f, behindTheStart.y(), 1e-3f, "now ahead");
    final var onScreen = Hud.project(Hud.inView(new Vector3f(0f, -10f, 100f), turn.orientation), 1280, 720, 75f);
    assertTrue(onScreen[1] < 360f, "drawn above the middle of the screen: " + onScreen[1]);
    final var worldRight = Hud.inView(new Vector3f(30f, 0f, 0f), turn.orientation);
    assertTrue(worldRight.x > 29f, "a half loop over the top keeps the ship's right where it was " + worldRight);
  }

  private static void settle(Turning turn) {
    for (int i = 0; i < 180; i++) {
      turn.step(STEP);
    }
  }

  private static Vector3f forward(Turning turn) {
    return turn.orientation.transform(new Vector3f(0f, 0f, -1f));
  }

  private static Vector3f up(Turning turn) {
    return turn.orientation.transform(new Vector3f(0f, 1f, 0f));
  }

  private static float degrees(Vector3f a, Vector3f b) {
    return (float) Math.toDegrees(a.angle(b));
  }

  @Test
  void fourWingsInAnXWithTheGunsTakingTurnsAcrossIt() {
    assertEquals(4, Art.PLAYER_GUNS.length);
    for (int i = 0; i < 4; i++) {
      final var gun = Art.PLAYER_GUNS[i];
      assertEquals(Art.WING_X[i], Math.signum(gun.x), "gun " + i);
      assertEquals(Art.WING_Y[i], Math.signum(gun.y), "gun " + i);
      assertTrue(Math.abs(gun.x) > Math.abs(gun.y), "the wings spread wider than they open");
      assertTrue(new Vector3f(gun.x, gun.y, 0f).length() < 1.3f, "the tips fit the ship's size");
      // each shot after the last comes from the opposite corner, or from the other wing on the far side
      final var next = Art.PLAYER_GUNS[(i + 1) % 4];
      assertTrue(Math.signum(next.x) != Math.signum(gun.x) || Math.signum(next.y) != Math.signum(gun.y));
    }
    final int[][] corners = new int[2][2];
    for (int i = 0; i < 4; i++) {
      corners[(Art.WING_X[i] + 1) / 2][(Art.WING_Y[i] + 1) / 2]++;
    }
    for (int[] row : corners) {
      assertEquals(1, row[0]);
      assertEquals(1, row[1]);
    }
  }

  @Test
  void turningFiresTheThrustersOnTheOtherSide() {
    for (int i = 0; i < 4; i++) {
      final boolean leftWing = Art.WING_X[i] < 0;
      final boolean lowerWing = Art.WING_Y[i] < 0;
      assertEquals(leftWing ? 1f : 0f, Exhaust.thrusterStrength(i, 1f, 0f), "turning right: thruster " + i);
      assertEquals(leftWing ? 0f : 1f, Exhaust.thrusterStrength(i, -1f, 0f), "turning left: thruster " + i);
      assertEquals(lowerWing ? 1f : 0f, Exhaust.thrusterStrength(i, 0f, 1f), "turning up: thruster " + i);
      assertEquals(lowerWing ? 0f : 1f, Exhaust.thrusterStrength(i, 0f, -1f), "turning down: thruster " + i);
      assertEquals(0f, Exhaust.thrusterStrength(i, 0f, 0f), "quiet without a turn");
    }
  }

  @Test
  void theStartPitchIsReadInDegreesAndABadValueStartsLevel() {
    assertEquals(180f, Turning.startPitch("180"));
    assertEquals(-90f, Turning.startPitch(" -90 "));
    assertEquals(45.5f, Turning.startPitch("45.5"));
    assertEquals(0f, Turning.startPitch(null), "absent: level, as without it");
    assertEquals(0f, Turning.startPitch(""));
    assertEquals(0f, Turning.startPitch("   "));
    assertEquals(0f, Turning.startPitch("upside down"), "not a number: level, no crash");
    assertEquals(0f, Turning.startPitch("NaN"));
    assertEquals(0f, Turning.startPitch("Infinity"));
  }

  @Test
  void aStartPitchTurnsTheShipAboutItsOwnRightAxisNoseUp() {
    final var turn = new Turning();
    turn.startPitched(90f);
    assertTrue(degrees(forward(turn), new Vector3f(0f, 1f, 0f)) < 0.01f, "90: straight up " + forward(turn));
    assertTrue(degrees(up(turn), new Vector3f(0f, 0f, 1f)) < 0.01f, "the top of the ship backwards " + up(turn));
    turn.startPitched(180f);
    assertTrue(degrees(forward(turn), new Vector3f(0f, 0f, 1f)) < 0.01f, "180: looking back " + forward(turn));
    assertTrue(degrees(up(turn), new Vector3f(0f, -1f, 0f)) < 0.01f, "upside down " + up(turn));
    assertEquals(0f, turn.yawSpeed);
    assertEquals(0f, turn.pitchSpeed, "it starts at rest");
    turn.startPitched(0f);
    assertTrue(degrees(forward(turn), new Vector3f(0f, 0f, -1f)) < 0.01f, "0: level, as without it");
    // steering stays relative to the ship: a little up from upside down turns it further over the top
    turn.startPitched(180f);
    turn.look(0f, 10f);
    settle(turn);
    assertTrue(forward(turn).y < -0.1f, "nose up, upside down, points to the world's floor " + forward(turn));
  }
}
