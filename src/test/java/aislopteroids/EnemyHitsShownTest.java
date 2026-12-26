package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import aislopteroids.model.Boss;
import aislopteroids.model.Difficulty;
import aislopteroids.model.Tuning;
import aislopteroids.model.World;
import java.util.Properties;
import org.junit.jupiter.api.Test;

class EnemyHitsShownTest {
  @Test
  void onePipPerHitLeftDownToTheLastHit() {
    assertEquals(3, PlayState.hitsShown(3, 3), "Normal, at first");
    assertEquals(2, PlayState.hitsShown(2, 3), "after one hit");
    assertEquals(1, PlayState.hitsShown(1, 3), "started with 3, one hit left");
  }

  @Test
  void hardCountsDownFromFour() {
    final int start = Tuning.of(Difficulty.HARD).enemyHealth;
    assertEquals(4, start);
    assertEquals(4, PlayState.hitsShown(4, start));
    assertEquals(2, PlayState.hitsShown(2, start));
    assertEquals(1, PlayState.hitsShown(1, start));
  }

  @Test
  void noPipsWhenOneHitDestroyedItFromTheStart() {
    assertEquals(0, PlayState.hitsShown(1, 1), "started with 1");
    final int scout = Tuning.of(Difficulty.NORMAL).scoutHealth;
    assertEquals(0, PlayState.hitsShown(scout, scout), "a scout");
    final var p = new Properties();
    p.setProperty("enemy.health", "1");
    final int one = Tuning.from(p).tuning().enemyHealth;
    assertEquals(0, PlayState.hitsShown(one, one), "enemy.health = 1");
  }

  @Test
  void theEnemyStartsWithItsHealthAsPips() {
    final int normal = Tuning.of(Difficulty.NORMAL).enemyHealth;
    assertEquals(3, PlayState.hitsShown(normal, normal), "Normal");
    final var p = new Properties();
    p.setProperty("enemy.health", "2");
    final int two = Tuning.from(p).tuning().enemyHealth;
    assertEquals(2, PlayState.hitsShown(two, two), "enemy.health = 2");
    assertEquals(1, PlayState.hitsShown(1, two), "enemy.health = 2, hit once");
  }

  @Test
  void theWorldRemembersWhatTheEnemyStartedWith() {
    final var t = Tuning.of(Difficulty.NORMAL);
    final var w = World.newGame(1L, t);
    final var big = w.summon(Boss.Kind.BIG);
    assertEquals(t.enemyHealth, big.startHealth);
    assertEquals(t.enemyHealth, big.health);
    final var scout = w.summon(Boss.Kind.SCOUT);
    assertEquals(t.scoutHealth, scout.startHealth);
    assertEquals(0, PlayState.hitsShown(scout.health, scout.startHealth));
  }

  @Test
  void pipsMakeTheLabelWider() {
    Hud.screen(1280, 720);
    assertEquals(0f, Hud.pipsWidth(0));
    assertTrue(Hud.pipsWidth(3) > Hud.pipsWidth(2));
    assertEquals(3 * (Hud.pip() + Hud.pipGap()), Hud.pipsWidth(3), 1e-6f);
  }
}
