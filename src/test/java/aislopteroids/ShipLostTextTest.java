package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;

import aislopteroids.model.GameEvent;
import org.junit.jupiter.api.Test;

class ShipLostTextTest {
  @Test
  void theMessageSaysWhatDestroyedTheShip() {
    assertEquals("SHIP LOST: HIT BY A ROCK", PlayState.shipLost(GameEvent.Cause.ROCK));
    assertEquals("SHIP LOST: SHOT BY THE ENEMY SHIP", PlayState.shipLost(GameEvent.Cause.ENEMY_SHOT));
    assertEquals("SHIP LOST: RAMMED THE ENEMY SHIP", PlayState.shipLost(GameEvent.Cause.ENEMY_SHIP));
    assertEquals("SHIP LOST: SHOT BY THE SCOUT", PlayState.shipLost(GameEvent.Cause.SCOUT_SHOT));
    assertEquals("SHIP LOST: RAMMED THE SCOUT", PlayState.shipLost(GameEvent.Cause.SCOUT));
  }

  @Test
  void theGameOverScreenNamesTheSameCause() {
    assertEquals("Last ship: hit by a rock", GameOverState.lastShip(GameEvent.Cause.ROCK));
    assertEquals("Last ship: rammed the scout", GameOverState.lastShip(GameEvent.Cause.SCOUT));
  }
}
