package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import aislopteroids.model.Difficulty;
import engine.core.Engine;
import engine.core.EngineConfig;
import engine.render.UiCanvas;
import engine.render.UiFont;

/** The title screen's page with the controls, drawn on a canvas that records where everything goes. */
class TitleLayoutTest {
  /** Something drawn; {@code text} is null for a rectangle. */
  private record Box(String text, float x, float y, float w, float h) {
    boolean holds(Box o) {
      return o.x >= this.x && o.y >= this.y && o.x + o.w <= this.x + this.w && o.y + o.h <= this.y + this.h;
    }

    boolean overlaps(Box o) {
      return o.x < this.x + this.w && this.x < o.x + o.w && o.y < this.y + this.h && this.y < o.y + o.h;
    }
  }

  /** Measures text like a sans-serif font at its pixel size, and keeps what is drawn (not the texts' shadows). */
  private static final class Recording implements UiCanvas {
    final List<Box> texts = new ArrayList<>();
    final List<Box> rects = new ArrayList<>();

    @Override
    public void drawRect(float x, float y, float w, float h, float r, float g, float b, float a) {
      this.rects.add(new Box(null, x, y, w, h));
    }

    @Override
    public void drawText(UiFont font, String text, float x, float y, float scale, float r, float g, float b, float a) {
      if (r + g + b > 0f) {
        this.texts.add(new Box(text, x, y, textWidth(font, text, scale), lineHeight(font, scale)));
      }
    }

    @Override
    public float textWidth(UiFont font, String text, float scale) {
      return text.length() * 0.55f * font.size() * scale;
    }

    @Override
    public float lineHeight(UiFont font, float scale) {
      return font.size() * 1.25f * scale;
    }
  }

  @TempDir
  Path userDir;
  private Engine engine;
  private AISlopTeroidsGame game;

  @BeforeEach
  void start() {
    System.setProperty("engine.userDir", this.userDir.toString());
    this.game = new AISlopTeroidsGame();
    this.engine = new Engine(EngineConfig.load("application.properties"), this.game);
    this.engine.startHeadless();
  }

  @AfterEach
  void stop() {
    this.engine.stop();
    System.clearProperty("engine.userDir");
  }

  @Test
  void theLaserLineIsWholeOnTheBackingAndOverlapsNothing() {
    for (Difficulty difficulty : Difficulty.values()) {
      check(difficulty, false);
    }
  }

  @Test
  void theLaserLineFitsAboveTheTuningLinesToo() throws IOException {
    Files.writeString(this.game.tuningFile(), "ship.maxSpeed = 35\nno.such.key = 1\n");
    for (Difficulty difficulty : Difficulty.values()) {
      check(difficulty, true);
    }
  }

  private void check(Difficulty difficulty, boolean tuned) {
    this.game.options().difficulty = difficulty;
    this.game.loadTuning();
    for (int[] size : new int[][] { { 1280, 720 }, { 2560, 1440 } }) {
      final var ui = new Recording();
      assertInstanceOf(TitleState.class, this.engine.states().current()).draw(this.engine, ui, size[0], size[1]);
      final var where = difficulty + " at " + size[0] + "x" + size[1];
      assertEquals(tuned, ui.texts.stream().anyMatch(t -> t.text.startsWith("Custom tuning")), where);
      assertEquals(tuned, ui.texts.stream().anyMatch(t -> t.text.startsWith("tuning.properties:")), where);
      final var lines = ui.texts.stream().filter(t -> t.text.equals(TitleState.LASER_NOTE)).toList();
      assertEquals(1, lines.size(), "the line shows once, " + where);
      assertEquals(1, ui.rects.size(), "the backing is the only panel, " + where);
      final var line = lines.get(0);
      final var backing = ui.rects.get(0);
      assertTrue(new Box(null, 0f, 0f, size[0], size[1]).holds(backing), "the backing is on screen, " + where);
      assertTrue(backing.holds(line), "the line is whole on the backing, " + where);
      for (Box other : ui.texts) {
        if (other != line) {
          assertTrue(!line.overlaps(other), "the line overlaps \"" + other.text + "\", " + where);
          assertTrue(backing.holds(other) || !backing.overlaps(other),
              "\"" + other.text + "\" sticks out of the backing, " + where);
        }
      }
    }
  }
}
