package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import aislopteroids.model.Ship;
import engine.render.UiCanvas;
import engine.render.UiFont;

class ShipReadoutsTest {
  /** Keeps the text drawn, measuring every character as 8 px wide. */
  private static final class Recording implements UiCanvas {
    final List<String> texts = new ArrayList<>();

    @Override
    public void drawRect(float x, float y, float w, float h, float r, float g, float b, float a) {
    }

    @Override
    public void drawText(UiFont font, String text, float x, float y, float scale, float r, float g, float b, float a) {
      this.texts.add(text);
    }

    @Override
    public float textWidth(UiFont font, String text, float scale) {
      return text.length() * 8f * scale;
    }

    @Override
    public float lineHeight(UiFont font, float scale) {
      return 16f * scale;
    }

    boolean drew(String start) {
      return this.texts.stream().anyMatch(t -> t.startsWith(start));
    }
  }

  private static Recording draw(boolean alive, View view) {
    final var ship = new Ship();
    ship.alive = alive;
    ship.battery = 10f;
    final var ui = new Recording();
    PlayState.shipReadouts(ui, 720, ship, view, 10f, 0f);
    return ui;
  }

  @Test
  void aLiveShipShowsItsReadoutsAtTheBottomLeftOutsideTheCockpit() {
    for (View view : new View[] { View.CLEAR, View.CHASE }) {
      final var ui = draw(true, view);
      assertTrue(ui.drew("SPEED"), "speed in " + view);
      assertTrue(ui.drew("JUMP"), "hyperspace in " + view);
      assertTrue(ui.drew("LASER"), "laser in " + view);
    }
  }

  @Test
  void inTheCockpitTheReadoutsAreOnTheGlassInstead() {
    assertEquals(List.of(), draw(true, View.COCKPIT).texts);
  }

  @Test
  void withoutAShipNoReadoutIsDrawnInAnyView() {
    for (View view : View.values()) {
      assertEquals(List.of(), draw(false, view).texts, "nothing while the ship is lost, in " + view);
    }
  }
}
