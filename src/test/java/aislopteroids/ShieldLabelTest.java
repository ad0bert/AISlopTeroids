package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ShieldLabelTest {
  private static final float LONG_AGO = Float.POSITIVE_INFINITY;

  @Test
  void theShieldCountsDownInWholeSecondsRoundedUp() {
    assertEquals("SHIELD 3", PlayState.shieldLabel(true, 3f, LONG_AGO));
    assertEquals("SHIELD 3", PlayState.shieldLabel(true, 2.01f, LONG_AGO));
    assertEquals("SHIELD 2", PlayState.shieldLabel(true, 2f, LONG_AGO));
    assertEquals("SHIELD 1", PlayState.shieldLabel(true, 0.3f, LONG_AGO));
  }

  @Test
  void itBlinksOnlyInTheLastSecond() {
    assertFalse(PlayState.shieldBlinks(3f));
    assertFalse(PlayState.shieldBlinks(1.01f));
    assertTrue(PlayState.shieldBlinks(1f));
    assertTrue(PlayState.shieldBlinks(0.1f));
    assertFalse(PlayState.shieldBlinks(0f), "gone");
  }

  @Test
  void shieldDownShowsForAboutASecond() {
    assertEquals("SHIELD DOWN", PlayState.shieldLabel(true, 0f, 0f));
    assertEquals("SHIELD DOWN", PlayState.shieldLabel(true, 0f, 0.9f));
    assertNull(PlayState.shieldLabel(true, 0f, PlayState.SHIELD_DOWN_SHOWN));
    assertNull(PlayState.shieldLabel(true, 0f, LONG_AGO), "never went down in this game");
    assertNull(PlayState.shieldLabel(false, 0f, 0.2f), "not for a lost ship");
    assertNull(PlayState.shieldLabel(false, 2f, LONG_AGO));
  }

  @Test
  void theCountdownIsGreenAndShieldDownIsAmber() {
    final float[] green = {0.6f, 1f, 0.8f};
    final float[] amber = {1f, 0.75f, 0.3f}; // the HUD's warning amber, as "CUSTOM TUNING"
    assertArrayEquals(green, PlayState.shieldColor(PlayState.shieldLabel(true, 3f, LONG_AGO)));
    assertArrayEquals(green, PlayState.shieldColor(PlayState.shieldLabel(true, 0.5f, LONG_AGO)));
    assertArrayEquals(amber, PlayState.shieldColor(PlayState.shieldLabel(true, 0f, 0.5f)));
  }
}
