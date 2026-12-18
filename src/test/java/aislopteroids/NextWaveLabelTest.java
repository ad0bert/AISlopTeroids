package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NextWaveLabelTest {
  @Test
  void aHeldWaveShowsTheCountAgainstTheLimit() {
    assertEquals("NEXT WAVE HELD (42/40)", PlayState.nextWaveLabel(true, false, 42, 40, 0f));
    assertEquals("NEXT WAVE HELD (7/4)", PlayState.nextWaveLabel(true, false, 7, 4, 0f));
    assertTrue(PlayState.nextWaveSteady(true, false), "steady amber");
  }

  @Test
  void belowTheLimitTheWaveWaitsForTheShip() {
    assertEquals("NEXT WAVE WITH YOUR SHIP", PlayState.nextWaveLabel(false, true, 12, 40, 0f));
    assertTrue(PlayState.nextWaveSteady(false, true), "steady amber, not a blinking 0");
  }

  @Test
  void otherwiseTheCountdownIsUnchanged() {
    assertEquals("NEXT WAVE 35", PlayState.nextWaveLabel(false, false, 20, 40, 35f));
    assertEquals("NEXT WAVE 3", PlayState.nextWaveLabel(false, false, 50, 40, 2.01f), "crowded, timer running");
    assertEquals("NEXT WAVE 1", PlayState.nextWaveLabel(false, false, 80, 0, 0.2f), "no limit");
    assertNull(PlayState.nextWaveLabel(false, false, 20, 40, Float.POSITIVE_INFINITY), "no countdown");
    assertFalse(PlayState.nextWaveSteady(false, false));
  }
}
