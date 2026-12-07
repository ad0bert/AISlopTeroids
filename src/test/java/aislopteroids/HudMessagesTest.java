package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class HudMessagesTest {
  private static List<String> texts(HudMessages m, float now, boolean shipAlive, String idle) {
    return m.lines(now, shipAlive, idle).stream().map(HudMessages.Line::text).toList();
  }

  @Test
  void theCauseStaysWithTheNewsOnItsOwnLineUntilTheNextShip() {
    final var m = new HudMessages();
    m.lost("SHIP LOST: HIT BY A ROCK");
    assertEquals(List.of("SHIP LOST: HIT BY A ROCK"), texts(m, 0f, false, null));
    m.say("WAVE 4", 2.5f, 0.5f);
    assertEquals(List.of("SHIP LOST: HIT BY A ROCK", "WAVE 4"), texts(m, 1f, false, null), "both at once");
    // the news is gone after its time, the cause is not
    assertEquals(List.of("SHIP LOST: HIT BY A ROCK"), texts(m, 3.5f, false, null));
    assertEquals(List.of("SHIP LOST: HIT BY A ROCK", "WAITING FOR A CLEAR SPACE"),
        texts(m, 6f, false, "WAITING FOR A CLEAR SPACE"));
    m.respawned();
    assertEquals(List.of(), texts(m, 6.1f, true, null), "cleared when the next ship appears");
    assertEquals(List.of(), texts(m, 6.1f, false, null));
  }

  @Test
  void theCauseIsNeverShownWhileAShipFlies() {
    final var m = new HudMessages();
    m.lost("SHIP LOST: SHOT BY THE SCOUT");
    m.say("EXTRA SHIP!", 2.5f, 0f);
    assertEquals(List.of("EXTRA SHIP!"), texts(m, 1f, true, null));
  }

  @Test
  void thePointsForARamStayWithTheCause() {
    final var m = new HudMessages();
    m.say("ENEMY SHIP DESTROYED  +1000", 2.5f, 0f);
    m.lost("SHIP LOST: RAMMED THE ENEMY SHIP", "ENEMY SHIP DESTROYED  +1000");
    m.clearNews();
    m.say("WAVE 5", 2.5f, 1f);
    assertEquals(List.of("SHIP LOST: RAMMED THE ENEMY SHIP", "ENEMY SHIP DESTROYED  +1000", "WAVE 5"),
        texts(m, 1.5f, false, null));
    assertEquals(List.of("SHIP LOST: RAMMED THE ENEMY SHIP", "ENEMY SHIP DESTROYED  +1000"),
        texts(m, 10f, false, null), "until the next ship, however long that takes");
  }

  @Test
  void newsFadesOutOverItsLastHalfSecond() {
    final var m = new HudMessages();
    m.say("WAVE 2", 2f, 0f);
    assertEquals(1f, m.lines(1f, true, null).getFirst().alpha());
    final float a = m.lines(1.75f, true, null).getFirst().alpha();
    assertTrue(a > 0.4f && a < 0.6f, "half faded: " + a);
    assertEquals(List.of(), texts(m, 2f, true, null));
  }
}
