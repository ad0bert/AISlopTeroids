package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import aislopteroids.model.Difficulty;
import aislopteroids.model.Tuning;
import java.util.Properties;
import org.junit.jupiter.api.Test;

class EnemyHitsShownTest {
  @Test
  void onePipPerHitLeft() {
    assertEquals(4, PlayState.hitsShown(4));
    assertEquals(3, PlayState.hitsShown(3), "Normal, at first");
    assertEquals(2, PlayState.hitsShown(2), "after one hit");
  }

  @Test
  void noPipsWhenOneHitDestroysIt() {
    assertEquals(0, PlayState.hitsShown(1), "a scout, or the last hit");
    assertEquals(0, PlayState.hitsShown(0));
    assertEquals(0, PlayState.hitsShown(Tuning.of(Difficulty.NORMAL).scoutHealth), "a scout");
  }

  @Test
  void theEnemyStartsWithItsHealthAsPips() {
    assertEquals(3, PlayState.hitsShown(Tuning.of(Difficulty.NORMAL).enemyHealth), "Normal");
    assertEquals(4, PlayState.hitsShown(Tuning.of(Difficulty.HARD).enemyHealth), "Hard");
    final var p = new Properties();
    p.setProperty("enemy.health", "4");
    assertEquals(4, PlayState.hitsShown(Tuning.from(p).tuning().enemyHealth), "enemy.health = 4");
    p.setProperty("enemy.health", "1");
    assertEquals(0, PlayState.hitsShown(Tuning.from(p).tuning().enemyHealth), "enemy.health = 1");
  }

  @Test
  void pipsMakeTheLabelWider() {
    assertEquals(0f, Hud.pipsWidth(0));
    assertTrue(Hud.pipsWidth(3) > Hud.pipsWidth(2));
    assertEquals(3 * (Hud.PIP + Hud.PIP_GAP), Hud.pipsWidth(3), 1e-6f);
  }
}
