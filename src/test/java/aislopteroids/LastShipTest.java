package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class LastShipTest {
  private static final float[] AMBER = {1f, 0.75f, 0.3f};
  private static final float[] GREEN = {0.6f, 1f, 0.8f};

  @Test
  void theReadoutIsAmberOnlyForTheLastShip() {
    assertArrayEquals(AMBER, PlayState.livesColor(1));
    assertArrayEquals(GREEN, PlayState.livesColor(2));
    assertArrayEquals(GREEN, PlayState.livesColor(7));
  }

  @Test
  void lastShipIsSaidOnlyWhenOneShipIsLeft() {
    assertEquals("LAST SHIP", PlayState.respawnNews(1));
    assertNull(PlayState.respawnNews(2));
    assertNull(PlayState.respawnNews(3));
  }
}
