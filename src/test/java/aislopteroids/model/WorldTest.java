package aislopteroids.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Random;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class WorldTest {
  private static final float DT = 1f / 60f;
  /** The numbers as released, which World.newGame(seed) plays with. */
  private static final Tuning T = new Tuning();

  private static float dist(Vector3f a, Vector3f b) {
    return World.delta(a, b, new Vector3f(), T.arena).length();
  }

  private static Controls fireAt(Vector3f aim) {
    return new Controls(new Vector3f(), new Vector3f(aim).normalize(), true);
  }

  /** A world with only what the test puts in: no asteroids, and the ship safe to be hit. */
  private static World empty() {
    final var w = World.newGame(1L);
    w.clearAsteroids();
    w.ship().invulnerable = 0f;
    w.drainEvents();
    return w;
  }

  private static void run(World w, float seconds, Controls c) {
    for (float t = 0f; t < seconds; t += DT) {
      w.step(DT, c);
    }
  }

  @Test
  void aNewGameStartsWithWaveOneAwayFromTheShip() {
    final var w = World.newGame(42L);
    assertEquals(1, w.wave());
    assertEquals(T.lives, w.lives());
    assertEquals(T.firstWaveRocks, w.asteroids().size());
    assertEquals(T.shieldTime, w.ship().invulnerable, "the first ship starts shielded, like every later one");
    for (Asteroid a : w.asteroids()) {
      assertEquals(Asteroid.Size.BIG, a.size);
      assertTrue(dist(a.position, w.ship().position) >= T.safeDistance);
    }
    assertEquals(List.of(new GameEvent.WaveStarted(1)), w.drainEvents());
    assertTrue(w.drainEvents().isEmpty(), "drained");
  }

  @Test
  void aBigAsteroidSplitsInTwoSmallOnesAndASmallOneIsDestroyed() {
    final var w = empty();
    w.addAsteroid(Asteroid.Size.BIG, new Vector3f(0f, 0f, -20f), new Vector3f());
    w.step(DT, fireAt(new Vector3f(0f, 0f, -1f)));
    run(w, 0.5f, Controls.NONE);

    final var pieces = w.asteroids();
    assertEquals(2, pieces.size(), "one shot split it");
    assertTrue(pieces.stream().allMatch(a -> a.size == Asteroid.Size.SMALL));
    assertTrue(w.score() >= T.scoreBigRock);
    assertTrue(w.drainEvents().stream().anyMatch(e -> e instanceof GameEvent.AsteroidDestroyed d
        && d.size() == Asteroid.Size.BIG && d.velocity().length() == 0f), "it stood still: so do its pieces");

    // shoot each small one: it goes away without splitting
    final var w2 = empty();
    final var small = w2.addAsteroid(Asteroid.Size.SMALL, new Vector3f(0f, 0f, -15f), new Vector3f());
    w2.step(DT, fireAt(new Vector3f(0f, 0f, -1f)));
    run(w2, 0.3f, Controls.NONE);
    assertFalse(w2.asteroids().contains(small));
    assertTrue(w2.asteroids().isEmpty());
    assertEquals(T.scoreSmallRock, w2.score());
  }

  @Test
  void theHalvesFlyApart() {
    final var w = empty();
    w.addAsteroid(Asteroid.Size.BIG, new Vector3f(0f, 0f, -20f), new Vector3f());
    w.step(DT, fireAt(new Vector3f(0f, 0f, -1f)));
    run(w, 0.3f, Controls.NONE);
    final var a = w.asteroids().get(0);
    final var b = w.asteroids().get(1);
    final float before = dist(a.position, b.position);
    run(w, 1f, Controls.NONE);
    assertTrue(dist(a.position, b.position) > before + 3f, "they separate");
  }

  @Test
  void bulletsRunOutAndTheFireRateIsLimited() {
    final var w = empty();
    w.step(DT, fireAt(new Vector3f(1f, 0f, 0f)));
    w.step(DT, fireAt(new Vector3f(1f, 0f, 0f)));
    assertEquals(1, w.bullets().size(), "the second shot waits for the cooldown");
    run(w, T.bulletTime + 0.1f, Controls.NONE);
    assertTrue(w.bullets().isEmpty());
  }

  @Test
  void holdingFireRunsTheBatteryFlatAndOnlyLettingGoRechargesIt() {
    final var w = empty();
    assertEquals(T.batteryShots, w.ship().battery);
    final var fire = fireAt(new Vector3f(1f, 0f, 0f));
    run(w, T.fireInterval * (T.batteryShots + 5), fire);
    final long shots = w.drainEvents().stream().filter(e -> e instanceof GameEvent.Shot).count();
    assertEquals(T.batteryShots, shots, "a full battery's worth, then nothing");
    run(w, 0.5f, fire);
    final var events = w.drainEvents();
    assertTrue(events.stream().noneMatch(e -> e instanceof GameEvent.Shot), "still flat while fire is held");
    assertTrue(events.stream().anyMatch(e -> e instanceof GameEvent.BatteryEmpty), "the gun says so");

    run(w, T.rechargeDelay + T.batteryShots / T.batteryRecharge + 0.1f, Controls.NONE);
    assertEquals(T.batteryShots, w.ship().battery, 1e-3f, "let go: it charges up again");
  }

  @Test
  void tappingFireDoesNotLetTheBatteryRecharge() {
    final var w = empty();
    final var fire = fireAt(new Vector3f(1f, 0f, 0f));
    for (int i = 0; i < T.batteryShots + 5; i++) {
      w.step(DT, fire);
      run(w, T.fireInterval, Controls.NONE); // let go, but not for long
    }
    assertTrue(w.ship().battery < 1f);
  }

  @Test
  void asteroidsThatMeetBounceOffEachOther() {
    final var w = empty();
    final var a = w.addAsteroid(Asteroid.Size.BIG, new Vector3f(-12f, 0f, -40f), new Vector3f(10f, 0f, 0f));
    final var b = w.addAsteroid(Asteroid.Size.BIG, new Vector3f(12f, 0f, -40f), new Vector3f(-10f, 0f, 0f));
    run(w, 2f, Controls.NONE);
    assertEquals(-10f * T.rockBounce, a.velocity.x, 1e-3f, "equal rocks head-on: they part, but much slower");
    assertEquals(10f * T.rockBounce, b.velocity.x, 1e-3f);
    assertTrue(dist(a.position, b.position) >= 2 * World.BIG_RADIUS - 1e-3f, "not inside each other");
    assertEquals(1, w.drainEvents().stream().filter(e -> e instanceof GameEvent.AsteroidsBumped).count());

    // a small one knocks into a big one, off-centre: momentum is kept, much of the energy is not
    final var w2 = empty();
    final var big = w2.addAsteroid(Asteroid.Size.BIG, new Vector3f(0f, 0f, -40f), new Vector3f());
    final var small = w2.addAsteroid(Asteroid.Size.SMALL, new Vector3f(-12f, 3f, -40f), new Vector3f(10f, 0f, 0f));
    final float spin = big.spinSpeed;
    final var spinAxis = new Vector3f(big.spinAxis);
    run(w2, 2f, Controls.NONE);
    assertTrue(big.velocity.x > 0f && big.velocity.x < 3f, "the big one was nudged");
    // masses as volumes: small = 1, big = 8
    final var momentum = new Vector3f(small.velocity).fma(8f, big.velocity);
    assertEquals(10f, momentum.x, 1e-3f, "momentum is kept");
    assertEquals(0f, momentum.y, 1e-3f);
    final float before = 0.5f * 100f;
    final float after = 0.5f * small.velocity.lengthSquared() + 0.5f * 8f * big.velocity.lengthSquared();
    assertTrue(after < 0.8f * before, "rock is not rubber: energy " + after + " of " + before);
    assertTrue(big.spinSpeed != spin || !big.spinAxis.equals(spinAxis, 1e-4f), "the scrape set it tumbling anew");
  }

  @Test
  void touchingAnAsteroidCostsALifeAndTheShipComesBackProtected() {
    final var w = empty();
    w.addAsteroid(Asteroid.Size.SMALL, new Vector3f(0f, 0f, -3f), new Vector3f(0f, 0f, 10f));
    run(w, 0.5f, Controls.NONE);
    assertEquals(T.lives - 1, w.lives());
    assertFalse(w.ship().alive);
    final var events = w.drainEvents();
    assertTrue(events.stream().anyMatch(e -> e instanceof GameEvent.ShipDestroyed));

    run(w, T.respawnDelay + 0.1f, Controls.NONE);
    assertTrue(w.ship().alive);
    assertTrue(w.ship().invulnerable > 0f);
    assertEquals(0f, w.ship().position.length(), 1e-4f, "back in the middle");

    // while protected, rocks pass through
    w.addAsteroid(Asteroid.Size.BIG, new Vector3f(), new Vector3f());
    run(w, 1f, Controls.NONE);
    assertEquals(T.lives - 1, w.lives());
  }

  private static long shieldDowns(List<GameEvent> events) {
    return events.stream().filter(e -> e instanceof GameEvent.ShieldDown).count();
  }

  @Test
  void theShieldGoingDownIsAnEventOncePerShip() {
    final var w = World.newGame(1L);
    w.clearAsteroids();
    w.drainEvents();
    run(w, T.shieldTime - 0.1f, Controls.NONE);
    assertEquals(0, shieldDowns(w.drainEvents()), "still shielded");
    run(w, 0.2f, Controls.NONE);
    assertEquals(0f, w.ship().invulnerable);
    assertEquals(1, shieldDowns(w.drainEvents()), "the moment it ran out");
    run(w, 5f, Controls.NONE);
    assertEquals(0, shieldDowns(w.drainEvents()), "only once");

    // the next ship has its own shield, and its own moment
    w.addAsteroid(Asteroid.Size.SMALL, new Vector3f(), new Vector3f());
    w.step(DT, Controls.NONE);
    assertFalse(w.ship().alive);
    run(w, T.respawnDelay + T.shieldTime + 1f, Controls.NONE);
    assertTrue(w.ship().alive);
    assertEquals(1, shieldDowns(w.drainEvents()));
  }

  @Test
  void aShipLostWhileShieldedHasNoShieldDown() {
    final var w = World.newGame(1L);
    w.clearAsteroids();
    w.drainEvents();
    run(w, 0.5f, Controls.NONE);
    // nothing can hit a shielded ship today; should something ever destroy one, its shield does not "go down" later
    w.destroyShip(GameEvent.Cause.ROCK);
    assertFalse(w.ship().alive);
    run(w, T.respawnDelay - 0.1f, Controls.NONE);
    assertFalse(w.ship().alive, "still on its way");
    assertEquals(0, shieldDowns(w.drainEvents()));
  }

  @Test
  void noShieldMeansNoShieldDown() {
    final var tuning = new Tuning();
    tuning.shieldTime = 0f;
    final var w = World.newGame(1L, tuning);
    w.clearAsteroids();
    run(w, 2f, Controls.NONE);
    assertTrue(w.ship().canBeHit());
    assertEquals(0, shieldDowns(w.drainEvents()));
  }

  /** A world whose ship was just destroyed, with nothing else in it. */
  private static World shipLost() {
    final var w = empty();
    w.addAsteroid(Asteroid.Size.SMALL, new Vector3f(), new Vector3f());
    w.step(DT, Controls.NONE);
    assertFalse(w.ship().alive);
    assertTrue(w.asteroids().isEmpty(), "the small rock that hit the ship was destroyed");
    w.drainEvents();
    return w;
  }

  private static boolean respawned(World w) {
    return w.drainEvents().stream().anyMatch(e -> e instanceof GameEvent.ShipRespawned);
  }

  @Test
  void theNextShipWaitsWhileARockIsNearTheMiddle() {
    final var w = shipLost();
    // its surface just inside the safe distance
    final var rock = w.addAsteroid(Asteroid.Size.BIG,
        new Vector3f(0f, 0f, T.safeDistance + World.BIG_RADIUS - 0.5f), new Vector3f());
    run(w, T.respawnDelay + 0.5f, Controls.NONE);
    assertFalse(w.ship().alive, "not into a rock");
    assertFalse(respawned(w));
    assertTrue(w.waitingForSpace());

    // the rock moves off: the ship comes in the very next step, fully shielded
    rock.position.set(0f, 0f, T.safeDistance + World.BIG_RADIUS + 0.5f);
    w.step(DT, Controls.NONE);
    assertTrue(w.ship().alive);
    assertFalse(w.waitingForSpace());
    assertEquals(T.shieldTime, w.ship().invulnerable, 1e-6f);
    assertEquals(0f, w.ship().position.length(), 1e-4f, "in the middle");
    assertTrue(respawned(w));
  }

  @Test
  void theNextShipComesWhenTheRockNearTheMiddleIsGone() {
    final var w = shipLost();
    w.addAsteroid(Asteroid.Size.SMALL, new Vector3f(3f, 4f, 0f), new Vector3f());
    run(w, T.respawnDelay + 1f, Controls.NONE);
    assertFalse(w.ship().alive);
    w.clearAsteroids();
    w.step(DT, Controls.NONE);
    assertTrue(w.ship().alive);
    assertEquals(T.shieldTime, w.ship().invulnerable, 1e-6f);
    assertTrue(respawned(w));
  }

  @Test
  void theNextShipWaitsWhileTheEnemyShipIsNearTheMiddle() {
    final var w = shipLost();
    final var boss = w.summonBoss();
    w.drainEvents();
    for (float t = 0f; t < T.respawnDelay + 0.5f; t += DT) {
      boss.position.set(0f, -10f, 0f); // it would dart off on its own
      w.step(DT, Controls.NONE);
    }
    assertFalse(w.ship().alive, "not into the enemy ship");
    assertFalse(respawned(w));

    boss.position.set(0f, -T.safeDistance - boss.radius() - 20f, 0f);
    w.step(DT, Controls.NONE);
    assertTrue(w.ship().alive);
    assertTrue(respawned(w));
  }

  @Test
  void theNextShipComesAnywayIfTheMiddleNeverClears() {
    final var w = shipLost();
    w.addAsteroid(Asteroid.Size.BIG, new Vector3f(0f, 0f, -10f), new Vector3f());
    run(w, T.respawnDelay + T.respawnMaxWait - 0.2f, Controls.NONE);
    assertFalse(w.ship().alive, "still waiting");
    assertTrue(w.waitingForSpace());
    assertFalse(respawned(w));
    run(w, 0.4f, Controls.NONE);
    assertTrue(w.ship().alive, "the game never stalls");
    assertTrue(respawned(w));
    assertTrue(w.ship().invulnerable > T.shieldTime - 0.4f, "shielded as ever");
    assertEquals(1, w.asteroids().size(), "the shield let the rock pass");
  }

  @Test
  void losingTheLastLifeEndsTheGame() {
    final var w = empty();
    for (int i = 0; i < T.lives; i++) {
      w.ship().invulnerable = 0f;
      w.addAsteroid(Asteroid.Size.SMALL, new Vector3f(w.ship().position), new Vector3f());
      w.step(DT, Controls.NONE);
      run(w, T.respawnDelay + 0.1f, Controls.NONE);
    }
    assertTrue(w.isGameOver());
    assertEquals(0, w.lives());
    assertTrue(w.drainEvents().stream().anyMatch(e -> e instanceof GameEvent.GameOver));
    final int score = w.score();
    run(w, 1f, fireAt(new Vector3f(0f, 0f, -1f)));
    assertTrue(w.bullets().stream().noneMatch(b -> !b.fromBoss), "no shooting after the end");
    assertEquals(score, w.score());
  }

  @Test
  void theNextWaveStartsWhenTheRocksAreGone() {
    final var w = empty();
    run(w, T.waveDelay + 0.1f, Controls.NONE);
    assertEquals(2, w.wave());
    assertEquals(T.firstWaveRocks + 1, w.asteroids().size(), "one more big asteroid per wave");
    assertTrue(w.drainEvents().contains(new GameEvent.WaveStarted(2)));
  }

  @Test
  void theWaveTimerBringsTheNextWaveOnTopOfTheRocksLeft() {
    final var w = World.newGame(1L);
    w.ship().invulnerable = 1000f;
    w.clearAsteroids();
    w.addAsteroid(Asteroid.Size.BIG, new Vector3f(0f, 0f, -T.arena + 5f), new Vector3f());
    w.drainEvents();
    assertEquals(T.waveInterval, w.nextWaveIn(), 0.01f);
    run(w, T.waveInterval - 1f, Controls.NONE);
    assertEquals(1, w.wave());
    assertEquals(1f, w.nextWaveIn(), 0.05f, "the countdown runs down");
    run(w, 1.1f, Controls.NONE);
    assertEquals(2, w.wave(), "time's up: the next wave comes though a rock is left");
    assertEquals(1 + T.firstWaveRocks + 1, w.asteroids().size(), "the new wave comes on top of the rock left");
    assertTrue(w.drainEvents().contains(new GameEvent.WaveStarted(2)));
    assertEquals(T.waveInterval, w.nextWaveIn(), 0.15f, "the timer starts again with the new wave");
  }

  /** A world on its wave timer's last second, with these rocks far from the ship (which cannot be hit). */
  private static World crowdedBy(Tuning t, int big, int small) {
    final var w = World.newGame(1L, t);
    w.ship().invulnerable = 100000f;
    w.clearAsteroids();
    for (int i = 0; i < big + small; i++) {
      // spread out on the far side, standing still: none touch, so the count stays as set
      final float x = -t.arena + 6f + (i % 10) * 12f;
      final float y = -t.arena + 6f + (i / 10) * 12f;
      w.addAsteroid(i < big ? Asteroid.Size.BIG : Asteroid.Size.SMALL, new Vector3f(x, y, -t.arena + 6f),
          new Vector3f());
    }
    run(w, t.waveInterval - 1f, Controls.NONE);
    w.drainEvents();
    return w;
  }

  @Test
  void theTimedWaveWaitsWhileTheArenaIsCrowded() {
    // 21 big rocks count 42: more than Normal's 40
    final var w = crowdedBy(new Tuning(), 21, 0);
    assertFalse(w.waveHeld(), "crowded, but the timer has not run out yet");
    run(w, 1.1f, Controls.NONE);
    assertEquals(1, w.wave(), "time's up, but the arena is crowded: the next wave waits");
    assertTrue(w.waveHeld(), "the HUD can tell the wave is held");
    assertEquals(42, w.crowdCount(), "21 big rocks count 42");
    assertFalse(w.waveWaitsForShip());
    assertEquals(0f, w.nextWaveIn(), "the countdown stays at 0, not below and not starting again");
    run(w, 10f, Controls.NONE);
    assertEquals(1, w.wave());
    assertEquals(0f, w.nextWaveIn());
    assertTrue(w.drainEvents().stream().noneMatch(e -> e instanceof GameEvent.WaveStarted));

    // a big rock breaks in two small ones: 20 big and 2 small count 42, still crowded
    final var rock = w.asteroids().getFirst();
    w.ship().position.set(rock.position).add(0f, 0f, 20f);
    w.step(DT, fireAt(new Vector3f(0f, 0f, -1f)));
    run(w, 0.5f, Controls.NONE);
    assertEquals(22, w.asteroids().size());
    assertEquals(1, w.wave(), "42 is still above the limit");
    // one small rock less: 41, still above
    w.clearAsteroids();
    for (int i = 0; i < 41; i++) {
      w.addAsteroid(Asteroid.Size.SMALL, new Vector3f(-T.arena + 6f + (i % 10) * 12f,
          -T.arena + 6f + (i / 10) * 12f, -T.arena + 6f), new Vector3f());
    }
    w.step(DT, Controls.NONE);
    assertEquals(1, w.wave(), "41 is above the limit");
    // and one more gone: 40 is at the limit, so the wave comes at once, on top of the rocks left
    w.clearAsteroids();
    for (int i = 0; i < 40; i++) {
      w.addAsteroid(Asteroid.Size.SMALL, new Vector3f(-T.arena + 6f + (i % 10) * 12f,
          -T.arena + 6f + (i / 10) * 12f, -T.arena + 6f), new Vector3f());
    }
    w.step(DT, Controls.NONE);
    assertEquals(2, w.wave(), "at the limit: the held wave starts");
    assertFalse(w.waveHeld(), "no longer held once the wave started");
    assertEquals(40 + T.firstWaveRocks + 1, w.asteroids().size());
    assertTrue(w.drainEvents().contains(new GameEvent.WaveStarted(2)));
    assertEquals(T.waveInterval, w.nextWaveIn(), 0.05f, "and the timer starts again");
  }

  @Test
  void noCrowdLimitWithZero() {
    final var t = new Tuning();
    t.crowdLimit = 0;
    final var w = crowdedBy(t, 30, 0);
    assertFalse(w.waveHeld());
    run(w, 1.1f, Controls.NONE);
    assertEquals(2, w.wave(), "no limit: the next wave comes on time, crowded or not");
    assertFalse(w.waveHeld(), "never held without a limit");
    assertEquals(30 + t.firstWaveRocks + 1, w.asteroids().size());
  }

  @Test
  void belowTheCrowdLimitTheTimedWaveComesAsBefore() {
    // 20 big rocks count 40: at the limit, so nothing changes against no limit at all
    final var off = new Tuning();
    off.crowdLimit = 0;
    final var held = crowdedBy(new Tuning(), 20, 0);
    final var free = crowdedBy(off, 20, 0);
    run(held, 1.1f, Controls.NONE);
    run(free, 1.1f, Controls.NONE);
    assertEquals(2, held.wave());
    assertFalse(held.waveHeld(), "at the limit: not held");
    assertEquals(free.asteroids().size(), held.asteroids().size());
    for (int i = 0; i < free.asteroids().size(); i++) {
      final var a = free.asteroids().get(i);
      final var b = held.asteroids().get(i);
      assertEquals(a.size, b.size);
      assertEquals(a.position, b.position, "the same rocks for the same seed");
      assertEquals(a.velocity, b.velocity);
    }
  }

  @Test
  void aHeldWaveStaysHeldWhileTheNextShipIsOnItsWay() {
    final var w = crowdedBy(new Tuning(), 21, 0);
    run(w, 1.1f, Controls.NONE);
    assertTrue(w.waveHeld());
    // lose the ship to a small rock dropped on it (22 rocks count 43: still crowded)
    w.ship().invulnerable = 0f;
    w.addAsteroid(Asteroid.Size.SMALL, new Vector3f(w.ship().position), new Vector3f());
    w.step(DT, Controls.NONE);
    assertFalse(w.ship().alive);
    assertTrue(w.waveHeld(), "still held while the next ship is on its way");
    assertFalse(w.waveWaitsForShip(), "held by the crowd, not only by the ship");
    assertEquals(0f, w.nextWaveIn());
    run(w, T.respawnDelay + T.respawnMaxWait + 0.5f, Controls.NONE);
    assertTrue(w.ship().alive, "the next ship is back");
    assertEquals(1, w.wave());
    assertTrue(w.waveHeld(), "and the wave is still held, the arena still crowded");
  }

  @Test
  void belowTheLimitATimedOutWaveWaitsForTheNextShip() {
    final var w = crowdedBy(new Tuning(), 21, 0);
    run(w, 1.1f, Controls.NONE);
    assertTrue(w.waveHeld());
    // lose the ship, and thin the arena out to the limit while the next ship is on its way
    w.ship().invulnerable = 0f;
    w.addAsteroid(Asteroid.Size.SMALL, new Vector3f(w.ship().position), new Vector3f());
    w.step(DT, Controls.NONE);
    assertFalse(w.ship().alive);
    w.clearAsteroids();
    for (int i = 0; i < 20; i++) {
      w.addAsteroid(Asteroid.Size.BIG, new Vector3f(-T.arena + 6f + (i % 10) * 12f,
          -T.arena + 6f + (i / 10) * 12f, -T.arena + 6f), new Vector3f());
    }
    w.step(DT, Controls.NONE);
    assertEquals(40, w.crowdCount());
    assertFalse(w.waveHeld(), "at the limit: no longer held by the crowd");
    assertTrue(w.waveWaitsForShip(), "but the wave waits for the next ship");
    assertEquals(1, w.wave());
    run(w, T.respawnDelay + T.respawnMaxWait + 0.5f, Controls.NONE);
    assertTrue(w.ship().alive, "the next ship is back");
    assertEquals(2, w.wave(), "and the wave starts as before");
    assertFalse(w.waveWaitsForShip());
  }

  @Test
  void noShipWaitWhileTheTimerRuns() {
    final var w = crowdedBy(new Tuning(), 5, 0);
    w.ship().invulnerable = 0f;
    w.addAsteroid(Asteroid.Size.SMALL, new Vector3f(w.ship().position), new Vector3f());
    w.step(DT, Controls.NONE);
    assertFalse(w.ship().alive);
    assertTrue(w.nextWaveIn() > 0f);
    assertFalse(w.waveWaitsForShip(), "the countdown, paused, as before");
  }

  @Test
  void clearingAWaveStartsTheTimerAgain() {
    final var w = empty();
    assertEquals(T.waveDelay, w.nextWaveIn(), 0.01f, "cleared: the countdown is the short wait for the next wave");
    run(w, T.waveDelay + 0.1f, Controls.NONE);
    assertEquals(2, w.wave());
    assertEquals(T.waveInterval, w.nextWaveIn(), 0.15f, "the new wave starts the timer again");
  }

  @Test
  void noWaveTimerWithAnIntervalOfZero() {
    final var t = new Tuning();
    t.waveInterval = 0f;
    final var w = World.newGame(1L, t);
    w.ship().invulnerable = 100000f;
    w.clearAsteroids();
    w.addAsteroid(Asteroid.Size.BIG, new Vector3f(0f, 0f, -t.arena + 5f), new Vector3f());
    assertTrue(Float.isInfinite(w.nextWaveIn()));
    run(w, 200f, Controls.NONE);
    assertEquals(1, w.wave());
  }

  @Test
  void theWaveTimerIsHeldWhileTheNextShipIsOnItsWay() {
    final var w = World.newGame(1L);
    w.clearAsteroids();
    w.ship().invulnerable = 0f;
    // a rock far off, so the timer (not clearing) brings the next wave
    w.addAsteroid(Asteroid.Size.BIG, new Vector3f(0f, 0f, -T.arena + 5f), new Vector3f());
    run(w, T.waveInterval - 1f, Controls.NONE);
    final float left = w.nextWaveIn();
    assertEquals(1f, left, 0.05f);
    // lose the ship to a small rock dropped on it
    w.addAsteroid(Asteroid.Size.SMALL, new Vector3f(w.ship().position), new Vector3f());
    w.step(DT, Controls.NONE);
    assertFalse(w.ship().alive);
    w.drainEvents();
    // the middle is busy, so the next ship waits as long as it can: far longer than the timer had left
    final var blocker = w.addAsteroid(Asteroid.Size.BIG, new Vector3f(0f, 0f, 10f), new Vector3f());
    for (float t = 0f; t < T.respawnDelay + T.respawnMaxWait - 0.2f; t += DT) {
      blocker.position.set(0f, 0f, 10f);
      blocker.velocity.zero();
      w.step(DT, Controls.NONE);
      assertEquals(left, w.nextWaveIn(), 1e-4f, "the countdown does not go down while there is no ship");
    }
    assertFalse(w.ship().alive);
    assertEquals(1, w.wave(), "no wave while the next ship waits");
    assertTrue(w.drainEvents().stream().noneMatch(e -> e instanceof GameEvent.WaveStarted));

    w.clearAsteroids();
    w.addAsteroid(Asteroid.Size.BIG, new Vector3f(0f, 0f, -T.arena + 5f), new Vector3f());
    w.step(DT, Controls.NONE);
    assertTrue(w.ship().alive);
    assertTrue(respawned(w));
    assertEquals(1, w.wave());
    assertEquals(left, w.nextWaveIn(), 0.05f, "the timer goes on from where it stopped");
    run(w, left - 0.1f, Controls.NONE);
    assertEquals(1, w.wave());
    run(w, 0.2f, Controls.NONE);
    assertEquals(2, w.wave(), "then the next wave comes");
  }

  @Test
  void aWaveThatStartsWhileTheNextShipIsOnItsWayKeepsClearOfTheMiddle() {
    final var t = new Tuning();
    t.respawnDelay = t.waveDelay + 2f; // the wave after clearing comes before the next ship
    for (long seed = 1L; seed <= 20L; seed++) {
      final var w = World.newGame(seed, t);
      w.clearAsteroids();
      w.ship().invulnerable = 0f;
      w.ship().position.set(30f, 0f, 0f); // lost away from the middle
      w.addAsteroid(Asteroid.Size.SMALL, new Vector3f(30f, 0f, 0f), new Vector3f());
      w.step(DT, Controls.NONE);
      assertFalse(w.ship().alive);
      assertTrue(w.asteroids().isEmpty());
      final var lost = new Vector3f(w.ship().position);
      w.drainEvents();
      run(w, t.waveDelay + 0.1f, Controls.NONE);
      assertEquals(2, w.wave(), "the wave after clearing comes while there is no ship");
      assertFalse(w.ship().alive);
      for (Asteroid a : w.asteroids()) {
        assertTrue(a.position.length() - a.radius() >= t.safeDistance - 0.5f,
            "clear of the middle, where the next ship appears: " + a.position);
        assertTrue(dist(a.position, lost) >= t.safeDistance - 0.5f, "and of where the ship was lost");
      }
    }
  }

  @Test
  void aWaveWhileTheNextShipIsOnItsWayStillStartsWhenTheArenaIsTooCrampedForBothDistances() {
    // custom tuning where no spot is both clear of the middle and of where the ship was lost: the rocks go where the
    // rules are missed by the least, instead of the game searching for ever
    final float[][] cramped = {{20f, 25f}, {20f, 30f}, {50f, 60f}, {120f, 175f}};
    for (float[] c : cramped) {
      final float arena = c[0];
      final float[][] losses = {{0f, 0f, 0f}, {arena - 2f, arena - 2f, arena - 2f}, {arena - 2f, 0f, 0f}};
      for (float[] l : losses) {
        final var t = new Tuning();
        t.arena = arena;
        t.safeDistance = c[1];
        t.firstWaveRocks = 3;
        t.shieldTime = 0f;
        t.respawnDelay = t.waveDelay + 2f;
        final var lost = new Vector3f(l[0], l[1], l[2]);
        final var w = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
          final var world = World.newGame(7L, t);
          world.clearAsteroids();
          world.ship().invulnerable = 0f;
          world.ship().position.set(lost);
          world.addAsteroid(Asteroid.Size.SMALL, new Vector3f(lost), new Vector3f());
          world.step(DT, Controls.NONE);
          assertFalse(world.ship().alive);
          run(world, t.waveDelay + 0.1f, Controls.NONE);
          return world;
        }, "arena " + arena + ", safe " + c[1] + ", lost at " + lost);
        assertEquals(2, w.wave(), "the wave starts");
        assertFalse(w.ship().alive);
        assertEquals(4, w.asteroids().size(), "with all its rocks");
        for (Asteroid a : w.asteroids()) {
          assertTrue(Math.abs(a.position.x) <= arena && Math.abs(a.position.y) <= arena
              && Math.abs(a.position.z) <= arena, "inside the arena: " + a.position);
        }
      }
    }
  }

  /**
   * When the rock first touches the ship within {@code seconds} if both keep their velocity, no shield; -1 if it does
   * not. Worked out apart from World: every copy up to {@code copies} arenas away, in double precision.
   */
  private static double hitWithin(World w, Asteroid a, double seconds, int copies) {
    final var s = w.ship();
    final double span = 2.0 * w.arena();
    final double reach = World.SHIP_RADIUS + a.radius();
    final double vx = (double) a.velocity.x - s.velocity.x;
    final double vy = (double) a.velocity.y - s.velocity.y;
    final double vz = (double) a.velocity.z - s.velocity.z;
    final double v2 = vx * vx + vy * vy + vz * vz;
    double first = -1.0;
    for (int i = -copies; i <= copies; i++) {
      for (int j = -copies; j <= copies; j++) {
        for (int k = -copies; k <= copies; k++) {
          final double x = (double) a.position.x - s.position.x + i * span;
          final double y = (double) a.position.y - s.position.y + j * span;
          final double z = (double) a.position.z - s.position.z + k * span;
          final double b = x * vx + y * vy + z * vz;
          final double c = x * x + y * y + z * z - reach * reach;
          final double disc = b * b - v2 * c;
          final double t = c <= 0.0 ? 0.0 : b < 0.0 && disc >= 0.0 ? (-b - Math.sqrt(disc)) / v2 : -1.0;
          if (t >= 0.0 && t <= seconds && (first < 0.0 || t < first)) {
            first = t;
          }
        }
      }
    }
    return first;
  }

  /** Starts the next wave at once around a ship with this position and velocity, without a shield or other rocks. */
  private static void nextWave(World w, Vector3f position, Vector3f velocity) {
    final int wave = w.wave();
    w.clearAsteroids();
    w.ship().invulnerable = 0f;
    w.ship().position.set(position);
    w.ship().velocity.set(velocity);
    w.step(DT, Controls.NONE);
    w.drainEvents();
    assertEquals(wave + 1, w.wave());
    assertTrue(w.ship().alive);
  }

  /** The tuning of a difficulty, with the next wave coming at once after clearing and no enemy ships. */
  private static Tuning wavesOnly(Difficulty d) {
    final var t = Tuning.of(d);
    t.waveDelay = 0f;
    t.enemyMinDelay = 1000f;
    t.enemyMaxDelay = 1000f;
    return t;
  }

  private static Vector3f direction(Random r) {
    return new Vector3f((float) r.nextGaussian(), (float) r.nextGaussian(), (float) r.nextGaussian()).normalize();
  }

  @Test
  void noRockOfANewWaveIsOnCourseToHitTheShipWithinThreeSeconds() {
    int waves = 0;
    for (Difficulty d : Difficulty.values()) {
      final var t = wavesOnly(d);
      for (float speed : new float[] {0f, 12f, 25f}) {
        for (long seed = 1L; seed <= 100L; seed++) {
          final var r = new Random(seed);
          final var w = World.newGame(seed, t);
          for (int wave = 2; wave <= 15; wave++) {
            // anywhere in the arena, so also next to its walls
            nextWave(w, new Vector3f(r.nextFloat(), r.nextFloat(), r.nextFloat()).mul(2f).sub(1f, 1f, 1f).mul(t.arena),
                direction(r).mul(speed));
            waves++;
            assertEquals(t.firstWaveRocks + wave - 1, w.asteroids().size());
            final float faster = t.rockSpeedPerWave * (wave - 1);
            for (Asteroid a : w.asteroids()) {
              final var what = d + ", ship at " + speed + " m/s, seed " + seed + ", wave " + wave;
              assertEquals(-1.0, hitWithin(w, a, 3.0, 1), what);
              assertTrue(dist(a.position, w.ship().position) >= t.safeDistance, what);
              final float v = a.velocity.length();
              assertTrue(v >= t.rockMinSpeed + faster - 1e-3f && v <= t.rockMaxSpeed + faster + 1e-3f, what);
            }
          }
        }
      }
    }
    assertEquals(12_600, waves);
  }

  @Test
  void newRocksKeepOffTheShipsCourseInASmallArenaWithFastRocksToo() {
    // they cross the arena several times in 3 seconds; there is still a clear course
    final var t = wavesOnly(Difficulty.NORMAL);
    t.arena = 30f;
    t.rockMinSpeed = 60f;
    t.rockMaxSpeed = 80f;
    for (long seed = 1L; seed <= 20L; seed++) {
      final var r = new Random(seed);
      final var w = World.newGame(seed, t);
      final var same = World.newGame(seed, t);
      for (int wave = 2; wave <= 6; wave++) {
        final var velocity = direction(r).mul(25f);
        nextWave(w, new Vector3f(), velocity);
        nextWave(same, new Vector3f(), velocity);
        for (int i = 0; i < w.asteroids().size(); i++) {
          final var a = w.asteroids().get(i);
          assertEquals(-1.0, hitWithin(w, a, 3.0, 7), "seed " + seed + ", wave " + wave);
          assertEquals(a.position, same.asteroids().get(i).position, "the same seed, the same rocks");
          assertEquals(a.velocity, same.asteroids().get(i).velocity, "the same seed, the same rocks");
        }
      }
    }
  }

  @Test
  void aWaveWithNoClearCourseStillStartsAtOnceWithAllItsRocksAtTheSafeDistance() {
    // rocks that hang still, and a ship so fast that it sweeps nearly all of a small arena in 3 seconds; the second safe
    // distance is more than the arena has
    for (float safe : new float[] {30f, 40f}) {
      final var t = wavesOnly(Difficulty.NORMAL);
      t.arena = 20f;
      t.safeDistance = safe;
      t.firstWaveRocks = 40;
      t.rockMinSpeed = 0f;
      t.rockMaxSpeed = 0f;
      t.rockSpeedPerWave = 0f;
      t.shipMaxSpeed = 1000f;
      final var w = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
        final var world = World.newGame(7L, t);
        nextWave(world, new Vector3f(), new Vector3f(400f, 500f, 600f));
        return world;
      });
      assertEquals(41, w.asteroids().size(), "all its rocks");
      int onCourse = 0;
      for (Asteroid a : w.asteroids()) {
        // 40 m is out of reach: then as far as it gets, close to the corners at 34.6 m
        assertTrue(w.distance(a.position, w.ship().position) >= 30f, "far from the ship: " + a.position);
        onCourse += hitWithin(w, a, 3.0, 47) >= 0.0 ? 1 : 0;
      }
      assertTrue(onCourse > 0, "really no way round it");
    }
  }

  @Test
  void theBossShootsAtThePlayerAndTakesThreeHits() {
    final var w = empty();
    final var boss = w.summonBoss();
    assertNotNull(boss);
    boss.position.set(0f, 0f, -30f);
    boss.velocity.zero();
    boss.turnTimer = 100f; // keep it still
    run(w, T.enemyFireInterval + 0.1f, Controls.NONE);
    final var shots = w.bullets().stream().filter(b -> b.fromBoss).toList();
    assertEquals(1, shots.size());
    final var toShip = World.delta(shots.get(0).position, w.ship().position, new Vector3f(), T.arena).normalize();
    final var heading = new Vector3f(shots.get(0).velocity).normalize();
    assertTrue(toShip.dot(heading) > Math.cos((float) Math.toRadians(T.enemyAimErrorDegrees) * 1.5), "aimed at the player, give or take");

    for (int hit = 1; hit <= T.enemyHealth; hit++) {
      w.ship().fireCooldown = 0f;
      w.step(DT, fireAt(new Vector3f(boss.position).normalize()));
      run(w, 0.6f, Controls.NONE);
      w.ship().invulnerable = 100f; // its shots must not end the test
    }
    assertNull(w.boss(), "gone after three hits");
    assertTrue(w.drainEvents().stream().anyMatch(e -> e instanceof GameEvent.BossDestroyed));
    assertEquals(2 * T.scoreEnemyHit + T.scoreEnemyDestroyed, w.score());
  }

  @Test
  void aBossBulletCostsALife() {
    final var w = empty();
    final var boss = w.summonBoss();
    boss.position.set(0f, 0f, -20f);
    boss.velocity.zero();
    boss.turnTimer = 100f;
    run(w, T.enemyFireInterval + 1.2f, Controls.NONE);
    assertEquals(T.lives - 1, w.lives());
  }

  @Test
  void theBossLeavesAfterAWhile() {
    final var w = empty();
    w.summonBoss();
    w.ship().invulnerable = 1000f;
    run(w, T.enemyStay + 0.1f, Controls.NONE);
    assertNull(w.boss());
    assertTrue(w.drainEvents().contains(new GameEvent.BossLeft(Boss.Kind.BIG)));
  }

  private static long leaving(List<GameEvent> events) {
    return events.stream().filter(e -> e instanceof GameEvent.BossLeaving).count();
  }

  @Test
  void eachKindWarnsOnceFiveSecondsBeforeItLeavesAndNamesItselfWhenItLeaves() {
    for (var kind : Boss.Kind.values()) {
      final var w = empty();
      final var boss = w.summon(kind);
      w.ship().invulnerable = 1000f;
      w.drainEvents();
      final float stay = kind == Boss.Kind.SCOUT ? T.scoutStay : T.enemyStay;
      assertEquals(stay, boss.timeLeft, 1e-4f);
      float time = 0f;
      float warnedAt = -1f;
      float leftAt = -1f;
      int warnings = 0;
      while (time < stay + 1f) {
        w.step(DT, Controls.NONE);
        time += DT;
        for (var e : w.drainEvents()) {
          if (e instanceof GameEvent.BossLeaving l) {
            assertEquals(kind, l.kind());
            warnings++;
            warnedAt = time;
          } else if (e instanceof GameEvent.BossLeft l) {
            assertEquals(kind, l.kind(), "a scout never leaves as the enemy ship");
            leftAt = time;
          }
        }
      }
      assertEquals(1, warnings, kind + ": exactly one warning for the visit");
      assertEquals(stay - World.LEAVING_WARNING, warnedAt, 2 * DT, kind + ": at 5 seconds left");
      assertEquals(stay, leftAt, 2 * DT, kind + ": then it left");
      assertNull(w.boss());
    }
  }

  @Test
  void anEnemyShipComingForLessThanFiveSecondsWarnsAtOnce() {
    final var t = new Tuning();
    t.enemyStay = 3f;
    t.scoutStay = 2f;
    for (var kind : Boss.Kind.values()) {
      final var w = World.newGame(5L, t);
      w.clearAsteroids();
      w.summon(kind);
      w.ship().invulnerable = 1000f;
      w.drainEvents();
      w.step(DT, Controls.NONE);
      assertEquals(List.of(new GameEvent.BossLeaving(kind)), w.drainEvents().stream()
          .filter(e -> e instanceof GameEvent.BossLeaving).toList(), kind + ": warned on the first step");
      run(w, 3.5f, Controls.NONE);
      final var rest = w.drainEvents();
      assertEquals(0, leaving(rest), "only once");
      assertTrue(rest.contains(new GameEvent.BossLeft(kind)));
    }
  }

  @Test
  void anEnemyShipDestroyedBeforeTheFiveSecondMarkGivesNoWarning() {
    final var w = empty();
    final var boss = w.summonBoss();
    boss.position.set(0f, 0f, -20f);
    boss.velocity.zero();
    boss.turnTimer = 100f;
    boss.health = 1;
    w.ship().invulnerable = 1000f;
    w.step(DT, fireAt(new Vector3f(0f, 0f, -1f)));
    run(w, 1f, Controls.NONE);
    assertNull(w.boss(), "shot down");
    run(w, T.enemyStay, Controls.NONE);
    final var events = w.drainEvents();
    assertTrue(events.stream().anyMatch(e -> e instanceof GameEvent.BossDestroyed));
    assertEquals(0, leaving(events), "nothing left to warn of");
    assertFalse(events.stream().anyMatch(e -> e instanceof GameEvent.BossLeft));
  }

  @Test
  void noWarningWhileTheShipIsLostAtTheFiveSecondMark() {
    final var w = empty();
    final var boss = w.summonBoss();
    boss.timeLeft = World.LEAVING_WARNING + 0.5f;
    w.destroyShip(GameEvent.Cause.ROCK);
    w.drainEvents();
    run(w, 1f, Controls.NONE);
    assertFalse(w.ship().alive, "still on its way");
    assertEquals(0, leaving(w.drainEvents()));
    run(w, World.LEAVING_WARNING, Controls.NONE);
    final var events = w.drainEvents();
    assertEquals(0, leaving(events), "not later either, when the next ship is out");
    assertTrue(events.contains(new GameEvent.BossLeft(Boss.Kind.BIG)));
  }

  @Test
  void theArenaWrapsAround() {
    final var p = new Vector3f(T.arena + 1f, -T.arena - 2f, 3f);
    World.wrap(p, T.arena);
    assertEquals(-T.arena + 1f, p.x, 1e-4f);
    assertEquals(T.arena - 2f, p.y, 1e-4f);
    assertEquals(3f, p.z, 1e-4f);
    final var a = new Vector3f(T.arena - 1f, 0f, 0f);
    final var b = new Vector3f(-T.arena + 1f, 0f, 0f);
    assertEquals(2f, dist(a, b), 1e-4f, "the short way, through the wall");

    // an asteroid touching across the wall still hits
    final var w = empty();
    w.ship().position.set(T.arena - 0.5f, 0f, 0f);
    w.addAsteroid(Asteroid.Size.SMALL, new Vector3f(-T.arena + 1f, 0f, 0f), new Vector3f());
    w.step(DT, Controls.NONE);
    assertFalse(w.ship().alive);
  }

  @Test
  void aRockFlyingStraightAtTheShipIsAThreatAndOneFlyingPastIsNot() {
    final var w = empty();
    final var rock = w.addAsteroid(Asteroid.Size.BIG, new Vector3f(0f, 0f, -20f), new Vector3f(0f, 0f, 15f));
    final var threats = w.threats(2f);
    assertEquals(1, threats.size());
    assertEquals(rock, threats.get(0).rock());
    assertFalse(threats.get(0).isShot());
    final float touch = (20f - World.BIG_RADIUS - World.SHIP_RADIUS) / 15f;
    assertEquals(touch, threats.get(0).seconds(), 1e-3f);
    assertTrue(w.threats(touch - 0.05f).isEmpty(), "not yet within a shorter time");

    final var past = empty();
    past.addAsteroid(Asteroid.Size.BIG, new Vector3f(10f, 0f, -20f), new Vector3f(0f, 0f, 15f));
    assertTrue(past.threats(2f).isEmpty(), "10 m to the side it flies past");

    // the ship's own motion counts: flying into a rock that stands still
    final var into = empty();
    into.addAsteroid(Asteroid.Size.SMALL, new Vector3f(0f, 0f, -20f), new Vector3f());
    assertTrue(into.threats(2f).isEmpty());
    into.ship().velocity.set(0f, 0f, -15f);
    assertEquals(1, into.threats(2f).size());

    // no ship to hit, no threats
    w.ship().alive = false;
    assertTrue(w.threats(2f).isEmpty());
  }

  @Test
  void aRockComingThroughTheArenasWallIsAThreat() {
    // the ship near one wall, the rock near the opposite one, flying out through it: it comes in behind the ship
    final var w = empty();
    w.ship().position.set(0f, 0f, T.arena - 5f);
    w.addAsteroid(Asteroid.Size.BIG, new Vector3f(0f, 0f, -T.arena + 5f), new Vector3f(0f, 0f, -15f));
    assertEquals(1, w.threats(2f).size());

    // a fast rock whose nearest copy flies away, while the copy beyond the other wall comes straight at the ship
    final var far = empty();
    far.addAsteroid(Asteroid.Size.BIG, new Vector3f(T.arena - 2f, 0f, 0f), new Vector3f(60f, 0f, 0f));
    final var threats = far.threats(2.5f);
    assertEquals(1, threats.size());
    assertEquals(-T.arena - 2f, threats.get(0).offset().x, 1e-3f, "the copy on the other side, not the nearest");
    assertEquals((T.arena + 2f - World.BIG_RADIUS - World.SHIP_RADIUS) / 60f, threats.get(0).seconds(), 1e-3f);
  }

  @Test
  void anEnemyShotAimedAtTheShipIsAThreatWhileItLasts() {
    final var w = empty();
    final var boss = w.summonBoss();
    boss.position.set(0f, 0f, -30f);
    boss.velocity.zero();
    boss.turnTimer = 100f; // it stays put
    boss.fireTimer = 0f;
    w.step(DT, Controls.NONE);
    final var shot = w.bullets().stream().filter(b -> b.fromBoss).findFirst().orElseThrow();
    final var threats = w.threats(2f);
    assertEquals(1, threats.size(), "the enemy ship's body is not a threat, its shot is");
    assertTrue(threats.get(0).isShot());
    assertEquals(shot, threats.get(0).shot());
    assertTrue(w.threats(0.5f).isEmpty(), "it needs more than half a second to get here");
    shot.timeLeft = 0.5f;
    assertTrue(w.threats(2f).isEmpty(), "it runs out before it gets here");
  }

  @Test
  void aRockArrivingJustAfterTheShieldIsAThreat() {
    final var w = empty();
    w.ship().invulnerable = 1f;
    final float way = World.BIG_RADIUS + World.SHIP_RADIUS + 1.2f * 15f;
    final var rock = w.addAsteroid(Asteroid.Size.BIG, new Vector3f(0f, 0f, -way), new Vector3f(0f, 0f, 15f));
    final var threats = w.threats(T.shipWarningTime);
    assertEquals(1, threats.size());
    assertEquals(rock, threats.get(0).rock());
    assertEquals(1.2f, threats.get(0).seconds(), 1e-3f);
    assertEquals(-way, threats.get(0).offset().z, 1e-3f, "where it is now, not when the shield ends");
    assertTrue(w.threats(1.1f).isEmpty(), "not yet within a shorter time");

    // and it does hit, about then
    run(w, 1.1f, Controls.NONE);
    assertTrue(w.ship().canBeHit(), "the shield is down, the rock not there yet");
    run(w, 0.2f, Controls.NONE);
    assertFalse(w.ship().alive);
  }

  @Test
  void whatTheShieldAbsorbsIsNoThreat() {
    // a rock that has passed through the ship before the shield ends: 60 m/s, there after 0.25 s, gone after 0.5 s
    final var w = empty();
    w.ship().invulnerable = 1f;
    w.addAsteroid(Asteroid.Size.SMALL, new Vector3f(0f, 0f, -20f), new Vector3f(0f, 0f, 60f));
    assertTrue(w.threats(T.shipWarningTime).isEmpty());
    w.ship().invulnerable = 0f;
    assertEquals(1, w.threats(T.shipWarningTime).size(), "without the shield it would hit");

    // more shield left than the warning looks ahead: nothing, not even a rock right on the ship
    final var longer = empty();
    longer.ship().invulnerable = T.shipWarningTime + 0.1f;
    longer.addAsteroid(Asteroid.Size.BIG, new Vector3f(1f, 0f, 0f), new Vector3f());
    longer.addAsteroid(Asteroid.Size.BIG, new Vector3f(0f, 0f, -20f), new Vector3f(0f, 0f, 15f));
    assertTrue(longer.threats(T.shipWarningTime).isEmpty());
  }

  @Test
  void aRockStillTouchingTheShipAsTheShieldEndsIsAThreat() {
    final var w = empty();
    w.ship().invulnerable = 0.8f;
    w.addAsteroid(Asteroid.Size.BIG, new Vector3f(1f, 0f, 0f), new Vector3f(1f, 0f, 0f));
    final var threats = w.threats(T.shipWarningTime);
    assertEquals(1, threats.size());
    assertEquals(0.8f, threats.get(0).seconds(), 1e-4f, "the shield's time left");
  }

  @Test
  void anEnemyShotIsAThreatToAShieldedShipOnlyIfItOutlastsTheShield() {
    final var w = empty();
    final var boss = w.summonBoss();
    boss.position.set(0f, 0f, -30f);
    boss.velocity.zero();
    boss.turnTimer = 100f; // it stays put
    boss.fireTimer = 0f;
    w.step(DT, Controls.NONE);
    final var shot = w.bullets().stream().filter(b -> b.fromBoss).findFirst().orElseThrow();
    // 1.2 s away, straight at the ship, with 1 s of shield left
    shot.velocity.set(0f, 0f, 20f);
    shot.position.set(0f, 0f, -(World.SHIP_RADIUS + World.BULLET_RADIUS + 1.2f * 20f));
    shot.timeLeft = 3f;
    w.ship().invulnerable = 1f;
    final var threats = w.threats(T.shipWarningTime);
    assertEquals(1, threats.size());
    assertEquals(shot, threats.get(0).shot());
    assertEquals(1.2f, threats.get(0).seconds(), 1e-3f);

    // one on the ship already, that would still be there as the shield ends, but runs out before
    shot.position.set(0f, 0f, 0f);
    shot.velocity.zero();
    assertEquals(1, w.threats(T.shipWarningTime).size());
    shot.timeLeft = 0.9f;
    assertTrue(w.threats(T.shipWarningTime).isEmpty(), "it expires before the shield ends");
  }

  @Test
  void aRockComingThroughTheArenasWallAfterTheShieldIsAThreat() {
    // its nearest copy flies away; the copy beyond the other wall arrives 0.2 s after the shield
    final var w = empty();
    w.ship().invulnerable = 1f;
    final float speed = (T.arena + 2f - World.BIG_RADIUS - World.SHIP_RADIUS) / 1.2f;
    w.addAsteroid(Asteroid.Size.BIG, new Vector3f(T.arena - 2f, 0f, 0f), new Vector3f(speed, 0f, 0f));
    final var threats = w.threats(T.shipWarningTime);
    assertEquals(1, threats.size());
    assertEquals(-T.arena - 2f, threats.get(0).offset().x, 1e-3f, "the copy on the other side, not the nearest");
    assertEquals(1.2f, threats.get(0).seconds(), 1e-3f);
  }

  @Test
  void thrustAcceleratesUpToTheTopSpeedTheShipCoastsLongAndBrakesToAStop() {
    final var w = empty();
    final var forward = new Controls(new Vector3f(0f, 0f, -1f), new Vector3f(0f, 0f, -1f), false);
    run(w, 3f, forward);
    assertEquals(T.shipMaxSpeed, w.ship().velocity.length(), 0.5f);
    run(w, 3f, Controls.NONE);
    assertTrue(w.ship().velocity.length() > T.shipMaxSpeed * 0.6f, "still going: " + w.ship().velocity.length());
    final var brake = new Controls(new Vector3f(), new Vector3f(0f, 0f, -1f), false, false, true);
    run(w, 1.5f, brake);
    assertEquals(0f, w.ship().velocity.length(), 1e-4f, "stopped, not going backwards");
  }

  @Test
  void theSameSeedPlaysTheSameGame() {
    final var a = World.newGame(7L);
    final var b = World.newGame(7L);
    final var c = new Controls(new Vector3f(0.3f, 0f, -1f), new Vector3f(0f, 0f, -1f), true);
    run(a, 5f, c);
    run(b, 5f, c);
    assertEquals(a.score(), b.score());
    assertEquals(a.asteroids().size(), b.asteroids().size());
    assertEquals(a.asteroids().get(0).position, b.asteroids().get(0).position);
  }

  @Test
  void everySoManyPointsBringAnExtraShip() {
    final var t = new Tuning();
    t.extraLifeEvery = 8 * t.scoreSmallRock;
    final var w = World.newGame(2L, t);
    w.clearAsteroids();
    w.ship().invulnerable = 0f;
    int extra = 0;
    for (int i = 0; i < 9; i++) {
      w.addAsteroid(Asteroid.Size.SMALL, new Vector3f(0f, 0f, -10f), new Vector3f());
      w.ship().fireCooldown = 0f;
      w.step(DT, fireAt(new Vector3f(0f, 0f, -1f)));
      run(w, 0.2f, Controls.NONE);
      assertTrue(w.asteroids().isEmpty());
      final long now = w.drainEvents().stream().filter(e -> e instanceof GameEvent.ExtraLife).count();
      assertEquals(i == 7 ? 1 : 0, now, "rock " + (i + 1));
      extra += (int) now;
    }
    assertEquals(1, extra);
    assertEquals(t.lives + 1, w.lives());
    assertEquals(10000, new Tuning().extraLifeEvery, "as in the original");
  }

  @Test
  void bigScoresAtOnceCanBringSeveralShipsAndNoneWhenTurnedOff() {
    final var t = new Tuning();
    t.extraLifeEvery = 500;
    t.scoreEnemyDestroyed = 1200;
    final var w = World.newGame(3L, t);
    w.clearAsteroids();
    final var boss = w.summonBoss();
    boss.health = 1;
    boss.position.set(0f, 0f, -15f);
    boss.velocity.zero();
    boss.turnTimer = 100f;
    w.step(DT, fireAt(new Vector3f(0f, 0f, -1f)));
    run(w, 0.4f, Controls.NONE);
    assertEquals(1200, w.score());
    assertEquals(t.lives + 2, w.lives(), "500 and 1000 passed in one go");
    assertTrue(w.drainEvents().contains(new GameEvent.ExtraLife(t.lives + 2)));

    t.extraLifeEvery = 0;
    final var none = World.newGame(3L, t);
    none.clearAsteroids();
    none.summonBoss().health = 1;
    none.boss().position.set(0f, 0f, -15f);
    none.boss().velocity.zero();
    none.boss().turnTimer = 100f;
    none.step(DT, fireAt(new Vector3f(0f, 0f, -1f)));
    run(none, 0.4f, Controls.NONE);
    assertEquals(1200, none.score());
    assertEquals(t.lives, none.lives());
  }

  @Test
  void hyperspaceJumpsSomewhereElseAndThenNeedsToCoolDown() {
    final var w = empty();
    final var jump = new Controls(new Vector3f(), new Vector3f(0f, 0f, -1f), false, true);
    w.ship().velocity.set(5f, 0f, 0f);
    w.step(DT, jump);
    final var events = w.drainEvents();
    final var hyper = events.stream().filter(e -> e instanceof GameEvent.Hyperspace).map(e -> (GameEvent.Hyperspace) e)
        .findFirst().orElseThrow();
    assertTrue(dist(hyper.from(), hyper.to()) > 1f, "somewhere else");
    assertEquals(0f, w.ship().velocity.length(), 1e-4f, "it comes out standing still");
    final var landed = new Vector3f(w.ship().position);
    for (int i = 0; i < 3; i++) {
      assertTrue(Math.abs(landed.get(i)) <= T.arena);
    }

    run(w, T.hyperspaceCooldown - 0.5f, jump);
    assertTrue(w.drainEvents().stream().noneMatch(e -> e instanceof GameEvent.Hyperspace), "still cooling down");
    run(w, 0.6f, jump);
    assertTrue(w.drainEvents().stream().anyMatch(e -> e instanceof GameEvent.Hyperspace), "ready again");
  }

  private static final Controls JUMP = new Controls(new Vector3f(), new Vector3f(0f, 0f, -1f), false, true);

  /** Jumps once, with the cooldown skipped, and returns where the ship came out. */
  private static Vector3f jumpNow(World w) {
    w.ship().hyperspaceCooldown = 0f;
    w.step(DT, JUMP);
    final var hyper = w.drainEvents().stream().filter(e -> e instanceof GameEvent.Hyperspace)
        .map(e -> (GameEvent.Hyperspace) e).findFirst().orElseThrow(() -> new AssertionError("no jump"));
    assertEquals(hyper.to(), w.ship().position, "the event tells where the ship is");
    return hyper.to();
  }

  /** The wrap-around distance from p to the nearest surface of the given rocks and enemy ship. */
  private static float clearance(Vector3f p, List<Vector3f> rocks, List<Float> radii, Vector3f enemy, float enemyRadius,
      float arena) {
    float nearest = World.delta(p, enemy, new Vector3f(), arena).length() - enemyRadius;
    for (int i = 0; i < rocks.size(); i++) {
      nearest = Math.min(nearest, World.delta(p, rocks.get(i), new Vector3f(), arena).length() - radii.get(i));
    }
    return nearest;
  }

  @Test
  void hyperspaceNeverComesOutInsideARockOrTheEnemyShip() {
    final var w = empty();
    final var r = new java.util.Random(73L);
    for (int i = 0; i < 150; i++) {
      final var size = i % 3 == 0 ? Asteroid.Size.SMALL : Asteroid.Size.BIG;
      final var p = new Vector3f(r.nextFloat(), r.nextFloat(), r.nextFloat()).mul(2f * T.arena).sub(T.arena, T.arena,
          T.arena);
      w.addAsteroid(size, p, new Vector3f()); // still: where they are before the step is where they are at the jump
    }
    final var enemy = w.summonBoss();
    int nearEnemy = 0;
    for (int jump = 0; jump < 1000; jump++) {
      w.ship().invulnerable = 1000f;
      enemy.timeLeft = 1000f;
      final var rocks = w.asteroids().stream().map(a -> new Vector3f(a.position)).toList();
      final var radii = w.asteroids().stream().map(Asteroid::radius).toList();
      final var enemyAt = new Vector3f(enemy.position);
      final var landed = jumpNow(w);
      final float clear = clearance(landed, rocks, radii, enemyAt, enemy.radius(), T.arena);
      assertTrue(clear >= World.HYPERSPACE_CLEARANCE,
          "jump " + jump + " came out " + clear + " m from a rock's or the enemy's surface");
      for (int i = 0; i < 3; i++) {
        assertTrue(Math.abs(landed.get(i)) <= T.arena);
      }
      if (World.delta(landed, enemyAt, new Vector3f(), T.arena).length() < 40f) {
        nearEnemy++;
      }
      assertEquals(0f, w.ship().velocity.length(), 1e-4f, "it comes out standing still");
      assertEquals(T.hyperspaceCooldown, w.ship().hyperspaceCooldown, 1e-4f, "the cooldown starts");
      assertTrue(w.ship().alive);
    }
    assertTrue(nearEnemy > 0, "still random: it may come out next to trouble");
  }

  @Test
  void aJumpIntoAFullArenaStillHappensAndTakesTheClearestTry() {
    final var t = new Tuning();
    t.arena = 40f;
    final var w = World.newGame(5L, t);
    w.clearAsteroids();
    // big rocks on a grid 20 m apart: no point is more than 17.3 m from a centre, so none is 15 m from a surface
    final List<Vector3f> rocks = new java.util.ArrayList<>();
    final List<Float> radii = new java.util.ArrayList<>();
    for (float x = -30f; x <= 30f; x += 20f) {
      for (float y = -30f; y <= 30f; y += 20f) {
        for (float z = -30f; z <= 30f; z += 20f) {
          final var a = w.addAsteroid(Asteroid.Size.BIG, new Vector3f(x, y, z), new Vector3f());
          rocks.add(new Vector3f(a.position));
          radii.add(a.radius());
        }
      }
    }
    final var far = new Vector3f(1000f); // no enemy ship: compare with a point nothing is near
    final var r = new java.util.Random(2L);
    double landedSum = 0;
    double randomSum = 0;
    final int jumps = 300;
    for (int jump = 0; jump < jumps; jump++) {
      w.ship().invulnerable = 1000f;
      final var landed = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> jumpNow(w), "no hang");
      final float clear = clearance(landed, rocks, radii, far, 0f, t.arena);
      assertTrue(clear < World.HYPERSPACE_CLEARANCE, "the arena really is full");
      assertTrue(clear > 0f, "outside every rock");
      assertEquals(0f, w.ship().velocity.length(), 1e-4f);
      assertEquals(t.hyperspaceCooldown, w.ship().hyperspaceCooldown, 1e-4f);
      landedSum += clear;
      final var random = new Vector3f(r.nextFloat(), r.nextFloat(), r.nextFloat()).mul(2f * t.arena).sub(t.arena,
          t.arena, t.arena);
      randomSum += clearance(random, rocks, radii, far, 0f, t.arena);
    }
    // the best of 20 tries is far clearer than one random point, which is how the jump picked before
    assertTrue(landedSum / jumps > randomSum / jumps + 2.0,
        "average clearance " + landedSum / jumps + " m against " + randomSum / jumps + " m for random points");
  }

  @Test
  void noJumpWhileTheShipIsGone() {
    final var w = empty();
    w.addAsteroid(Asteroid.Size.SMALL, new Vector3f(w.ship().position), new Vector3f());
    w.step(DT, Controls.NONE);
    assertFalse(w.ship().alive);
    w.step(DT, new Controls(new Vector3f(), new Vector3f(0f, 0f, -1f), false, true));
    assertTrue(w.drainEvents().stream().noneMatch(e -> e instanceof GameEvent.Hyperspace));
  }

  private static World withScout(Tuning t) {
    final var w = World.newGame(9L, t);
    w.clearAsteroids();
    w.ship().invulnerable = 1000f;
    w.drainEvents();
    final var scout = w.summon(Boss.Kind.SCOUT);
    scout.position.set(0f, 0f, -30f);
    scout.velocity.zero();
    scout.turnTimer = 100f;
    return w;
  }

  @Test
  void theScoutTakesOneHitAndScoresMore() {
    final var t = new Tuning();
    t.scoutDodgeChance = 0f;
    final var w = withScout(t);
    assertEquals(World.SCOUT_RADIUS, w.boss().radius());
    w.step(DT, fireAt(new Vector3f(0f, 0f, -1f)));
    run(w, 0.6f, Controls.NONE);
    assertNull(w.boss());
    assertEquals(t.scoreScoutDestroyed, w.score());
    assertTrue(w.drainEvents().stream().anyMatch(e -> e instanceof GameEvent.BossDestroyed d
        && d.kind() == Boss.Kind.SCOUT && d.points() == t.scoreScoutDestroyed && d.velocity() != null));
  }

  @Test
  void aScoutThatSeesTheShotComingSwervesOutOfItsWay() {
    final var t = new Tuning();
    t.scoutDodgeChance = 1f;
    final var w = withScout(t);
    w.step(DT, fireAt(new Vector3f(0f, 0f, -1f)));
    run(w, 0.6f, Controls.NONE);
    assertNotNull(w.boss(), "it got out of the way");
    assertTrue(w.boss().velocity.length() > 1f);
    assertEquals(0f, w.boss().velocity.z, 1e-3f, "across the shot's path, not along it");
    assertEquals(0, w.score());
  }

  @Test
  void scoutsComeFromTheirWaveOnAndEnemiesComeSoonerLater() {
    final var t = new Tuning();
    t.scoutChance = 1f;
    t.scoutFromWave = 2;
    t.enemyMinDelay = 5f;
    t.enemyMaxDelay = 5f;
    t.firstWaveRocks = 1;
    final var w = World.newGame(4L, t);
    w.ship().invulnerable = 1000f;
    assertEquals(5f, w.enemyDelay(), 1e-4f);
    run(w, 5.1f, Controls.NONE);
    assertNotNull(w.boss());
    assertEquals(Boss.Kind.BIG, w.boss().kind, "wave 1: still the big one");

    // on to wave 2: the wait after this one is shorter, and the next one is a scout
    w.clearAsteroids();
    run(w, t.waveDelay + 0.1f, Controls.NONE);
    assertEquals(2, w.wave());
    w.boss().timeLeft = 0.01f;
    run(w, 0.05f, Controls.NONE);
    assertNull(w.boss());
    assertEquals(5f * (1f - t.enemyWaitCutPerWave), w.enemyDelay(), 0.1f, "a shorter wait in wave 2");
    run(w, w.enemyDelay() + 0.1f, Controls.NONE);
    assertNotNull(w.boss());
    assertEquals(Boss.Kind.SCOUT, w.boss().kind);
  }

  @Test
  void theWaitForEnemiesStopsShrinkingAtFortyPercent() {
    final var t = new Tuning();
    t.enemyMinDelay = 10f;
    t.enemyMaxDelay = 10f;
    t.enemyWaitCutPerWave = 0.5f;
    t.firstWaveRocks = 1;
    final var w = World.newGame(4L, t);
    w.ship().invulnerable = 100000f;
    for (int wave = 1; wave < 5; wave++) {
      w.clearAsteroids();
      run(w, t.waveDelay + 0.1f, Controls.NONE);
    }
    assertEquals(5, w.wave());
    w.summonBoss().timeLeft = 0.01f;
    run(w, 0.05f, Controls.NONE);
    assertEquals(4f, w.enemyDelay(), 0.05f);
  }

  @Test
  void theAttractWorldHasNoShipAndNoBoss() {
    final var w = World.attract(3L, 6);
    assertNull(w.ship());
    run(w, 60f, Controls.NONE);
    assertEquals(6, w.asteroids().size());
    assertNull(w.boss());
  }

  // ----- what destroyed the ship

  /** Runs until the ship is lost (at most {@code seconds}) and returns what destroyed it, or null. */
  private static GameEvent.Cause lostTo(World w, float seconds) {
    for (float t = 0f; t < seconds; t += DT) {
      w.step(DT, Controls.NONE);
      for (GameEvent e : w.drainEvents()) {
        if (e instanceof GameEvent.ShipDestroyed d) {
          return d.cause();
        }
      }
    }
    return null;
  }

  /** An empty world, as {@link #empty()}, with enemies that aim true and this kind of enemy 20 ahead, still. */
  private static World facing(Boss.Kind kind) {
    final var t = new Tuning();
    t.enemyAimErrorDegrees = 0f;
    t.scoutAimErrorDegrees = 0f;
    final var w = World.newGame(1L, t);
    w.clearAsteroids();
    w.ship().invulnerable = 0f;
    final var b = w.summon(kind);
    b.position.set(0f, 0f, -20f);
    b.velocity.zero();
    b.turnTimer = 100f;
    w.drainEvents();
    return w;
  }

  @Test
  void aRockThatHitsTheShipIsNamedAsTheCause() {
    final var w = empty();
    w.addAsteroid(Asteroid.Size.SMALL, new Vector3f(0f, 0f, -3f), new Vector3f(0f, 0f, 10f));
    assertEquals(GameEvent.Cause.ROCK, lostTo(w, 1f));
  }

  @Test
  void anEnemyShotThatHitsTheShipIsNamedAsTheCause() {
    final var w = facing(Boss.Kind.BIG);
    assertEquals(GameEvent.Cause.ENEMY_SHOT, lostTo(w, T.enemyFireInterval + 1.5f));
    assertNotNull(w.boss(), "the shot, not the ship itself");
  }

  @Test
  void rammingTheEnemyShipIsNamedAsTheCause() {
    final var w = facing(Boss.Kind.BIG);
    w.boss().position.set(0f, 0f, -2f);
    assertEquals(GameEvent.Cause.ENEMY_SHIP, lostTo(w, DT));
  }

  @Test
  void aScoutShotThatHitsTheShipIsNamedAsTheCause() {
    final var w = facing(Boss.Kind.SCOUT);
    assertEquals(GameEvent.Cause.SCOUT_SHOT, lostTo(w, T.scoutFireInterval + 1.5f));
  }

  @Test
  void rammingTheScoutIsNamedAsTheCause() {
    final var w = facing(Boss.Kind.SCOUT);
    w.boss().position.set(0f, 0f, -2f);
    assertEquals(GameEvent.Cause.SCOUT, lostTo(w, DT));
  }
}
