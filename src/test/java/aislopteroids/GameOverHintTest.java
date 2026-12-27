package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.jogamp.newt.event.KeyEvent;

import aislopteroids.model.GameEvent;
import engine.core.Engine;
import engine.core.EngineConfig;
import engine.input.Gamepad;
import engine.input.InputListener;
import engine.input.InputState;
import engine.messaging.MessageService;
import engine.render.UiCanvas;
import engine.render.UiFont;

/**
 * The game-over screen's hints offer a click exactly when one works. Every scene is played again for each of its
 * steps: up to that step, then the screen is drawn, then a click shows whether the hint was right.
 */
class GameOverHintTest {
  private static final int SECOND = 60;
  private static final int WIDTH = 1280;
  private static final int HEIGHT = 720;
  private static final String NAME_CLICK = "Type your name, then Enter (or click) to save it";
  private static final String NAME = "Type your name, then Enter to save it";
  private static final String AGAIN_CLICK = "Enter or click: play again      Q: title screen";
  private static final String AGAIN = "Enter: play again      Q: title screen";
  private static final List<String> HINTS = List.of(NAME_CLICK, NAME, AGAIN_CLICK, AGAIN);
  /** A player who does nothing. */
  private static final IntConsumer NOTHING = step -> {
  };

  /** One thing drawn, with its place, size and colour; {@code text} is null for a rectangle. */
  private record Op(String text, UiFont font, float x, float y, float w, float h, float r, float g, float b, float a) {
  }

  /** Keeps everything drawn, in order, measuring every character as 8 px wide and a line as 16 px. */
  private static final class Recording implements UiCanvas {
    final List<Op> ops = new ArrayList<>();

    @Override
    public void drawRect(float x, float y, float w, float h, float r, float g, float b, float a) {
      this.ops.add(new Op(null, null, x, y, w, h, r, g, b, a));
    }

    @Override
    public void drawText(UiFont font, String text, float x, float y, float scale, float r, float g, float b, float a) {
      this.ops.add(new Op(text, font, x, y, textWidth(font, text, scale), lineHeight(font, scale), r, g, b, a));
    }

    @Override
    public float textWidth(UiFont font, String text, float scale) {
      return text.length() * 8f * scale;
    }

    @Override
    public float lineHeight(UiFont font, float scale) {
      return 16f * scale;
    }
  }

  @TempDir
  Path userDir;
  private Engine engine;
  private AISlopTeroidsGame game;
  private InputState input;
  private InputListener keyboard;
  /** The next game's score: each is better than the last, so it is always in the table. */
  private int score = 500;

  @BeforeEach
  void start() {
    System.setProperty("engine.userDir", this.userDir.toString());
    this.game = new AISlopTeroidsGame();
    this.engine = new Engine(EngineConfig.load("application.properties"), this.game);
    this.engine.startHeadless();
    this.input = this.engine.input();
    this.input.gamepadConnected(0, "test pad");
    this.keyboard = new InputListener(new MessageService(), this.input);
  }

  @AfterEach
  void stop() {
    this.engine.stop();
    System.clearProperty("engine.userDir");
  }

  @Test
  void theNameHintOffersAClickAfterAQuietSecond() {
    final var hints = hints(true, 2 * SECOND, NOTHING);
    assertChange(hints, 1, NAME, NAME_CLICK, SECOND);
  }

  @Test
  void theResultHintComesWithTheClickIfNothingWasFired() {
    final var hints = hints(false, 2 * SECOND, NOTHING);
    assertChange(hints, 1, null, AGAIN_CLICK, SECOND * 3 / 2);
  }

  @Test
  void theResultHintLeavesTheClickOutUntilASecondAfterTheLastShot() {
    final var hints = hints(false, 3 * SECOND, at(SECOND, this::press, this::release));
    assertChange(hints, SECOND, null, AGAIN, SECOND * 3 / 2, 2 * SECOND);
    assertChange(hints, SECOND * 3 / 2 + 2, AGAIN, AGAIN_CLICK, 2 * SECOND + 1);
  }

  @Test
  void afterSavingWithEnterTheClickIsOfferedOnceItStartsAGame() {
    final int saved = 2 * SECOND;
    final var hints = hints(true, 3 * SECOND, at(saved, () -> key(KeyEvent.VK_ENTER, '\r'),
        () -> release(KeyEvent.VK_ENTER, '\r')));
    assertEquals(NAME_CLICK, hints.get(saved));
    assertChange(hints, saved + 1, AGAIN, AGAIN_CLICK, saved + SECOND * 6 / 10);
  }

  @Test
  void afterSavingWithAClickTheNextOneIsOfferedAfterAnotherQuietSecond() {
    final int saved = 2 * SECOND;
    final var hints = hints(true, 4 * SECOND, at(saved, this::press, this::release));
    assertEquals(NAME_CLICK, hints.get(saved));
    assertChange(hints, saved + 1, AGAIN, AGAIN_CLICK, saved + SECOND + 1);
  }

  @Test
  void clickingTwiceASecondIsNeverOfferedAClick() {
    final int last = 4 * SECOND; // the last click
    final IntConsumer clicking = step -> {
      if (step <= last && step % (SECOND / 2) == 0) {
        press();
      } else if (step % (SECOND / 2) == 1) {
        release();
      }
    };
    final var naming = hints(true, last + 2 * SECOND, clicking);
    assertChange(naming, 1, NAME, NAME_CLICK, last + SECOND + 1);
    final var result = hints(false, last + 2 * SECOND, clicking);
    assertChange(result, SECOND * 3 / 2 + 2, AGAIN, AGAIN_CLICK, last + SECOND + 1);
  }

  @Test
  void holdingAnythingBoundToFireIsNotOfferedAClick() {
    held("the left button", this::press, this::release);
    held("Ctrl", () -> this.input.keyDown(KeyEvent.VK_CONTROL), () -> this.input.keyUp(KeyEvent.VK_CONTROL));
    held("RB", () -> this.input.gamepadButton(0, Gamepad.BUTTON_RIGHT_BUMPER, true),
        () -> this.input.gamepadButton(0, Gamepad.BUTTON_RIGHT_BUMPER, false));
    held("RT", () -> this.input.gamepadAxis(0, Gamepad.AXIS_RIGHT_TRIGGER, 1f),
        () -> this.input.gamepadAxis(0, Gamepad.AXIS_RIGHT_TRIGGER, 0f));
    held("A", () -> this.input.gamepadButton(0, Gamepad.BUTTON_A, true),
        () -> this.input.gamepadButton(0, Gamepad.BUTTON_A, false));
  }

  private void held(String what, Runnable press, Runnable release) {
    final int released = 2 * SECOND;
    final IntConsumer holding = step -> {
      if (step == 5) {
        press.run();
      } else if (step == released) {
        release.run();
      }
    };
    for (boolean naming : new boolean[] {true, false}) {
      final var hints = hints(naming, released + SECOND * 3 / 2, holding);
      assertEquals(naming ? NAME : AGAIN, hints.get(released), what);
      assertChange(hints, SECOND * 3 / 2 + 2, naming ? NAME : AGAIN, naming ? NAME_CLICK : AGAIN_CLICK,
          released + SECOND);
    }
  }

  @Test
  void anFInTheNameTakesTheClickAwayForASecond() {
    final int typed = 2 * SECOND;
    final var hints = hints(true, 4 * SECOND, at(typed, () -> key(KeyEvent.VK_F, 'f'),
        () -> release(KeyEvent.VK_F, 'f')));
    assertEquals("f", field(state(), "name").toString());
    assertEquals(NAME_CLICK, hints.get(typed));
    assertChange(hints, typed + 1, NAME, NAME_CLICK, typed + SECOND + 1);
  }

  @Test
  void anotherLetterKeepsTheClick() {
    final int typed = 2 * SECOND;
    final var hints = hints(true, 3 * SECOND, at(typed, () -> key(KeyEvent.VK_X, 'x'),
        () -> release(KeyEvent.VK_X, 'x')));
    assertChange(hints, 1, NAME, NAME_CLICK, SECOND);
  }

  @Test
  void onlyTheHintsTextChanges() {
    for (boolean naming : new boolean[] {true, false}) {
      for (int steps = 2 * SECOND; steps < 3 * SECOND; steps += 7) { // through the blinking
        this.score = 500;
        open(naming);
        run(steps, NOTHING);
        final var offered = draw();
        this.score = 500; // the same screen again
        open(naming);
        run(steps, at(steps - 2, () -> this.input.keyDown(KeyEvent.VK_CONTROL), // fires, but is no click
            () -> this.input.keyUp(KeyEvent.VK_CONTROL)));
        final var not = draw();
        assertEquals(offered.size(), not.size());
        int changed = 0;
        for (int i = 0; i < offered.size(); i++) {
          final var a = offered.get(i);
          final var b = not.get(i);
          if (isHint(a)) {
            assertNotEquals(a.text(), b.text());
            assertEquals(new Op(null, a.font(), 0f, a.y(), 0f, a.h(), a.r(), a.g(), a.b(), a.a()),
                new Op(null, b.font(), 0f, b.y(), 0f, b.h(), b.r(), b.g(), b.b(), b.a()));
            assertEquals(a.x() + a.w() / 2f, b.x() + b.w() / 2f, 0.01f, "centered as before");
            changed++;
          } else {
            assertEquals(a, b, "the rest does not move");
          }
        }
        assertEquals(2, changed, "the hint and its shadow");
      }
    }
  }

  // ----- the scenes

  /**
   * The hint after each step of a scene (index 0: when the screen has opened; null: none), checked against a click made
   * right then.
   *
   * @param naming whether the game's score is in the table
   * @param player what the player does before each step, the first being 0
   */
  private List<String> hints(boolean naming, int steps, IntConsumer player) {
    final var hints = new ArrayList<String>();
    for (int n = 0; n <= steps; n++) {
      open(naming);
      run(n, player);
      final var hint = hint(draw());
      hints.add(hint);
      final boolean wasNaming = naming();
      assertEquals(wasNaming, NAME.equals(hint) || NAME_CLICK.equals(hint), "the name's hint");
      if (hint != null) {
        final boolean offered = hint.equals(NAME_CLICK) || hint.equals(AGAIN_CLICK);
        assertEquals(offered, clickCounts(wasNaming), "a click after step " + n + ", with the hint: " + hint);
      }
    }
    open(naming); // leaves the scene's end for the test to look at
    run(steps, player);
    return hints;
  }

  /**
   * Checks that the hint is {@code before} from this step on, and {@code after} from the step {@code change} (give or
   * take one: the steps' sum is not exact) to the step {@code until} or the end.
   */
  private static void assertChange(List<String> hints, int from, String before, String after, int change, int until) {
    for (int i = from; i < until; i++) {
      if (Math.abs(i - change) > 1) {
        assertEquals(i < change ? before : after, hints.get(i), "after step " + i);
      }
    }
  }

  private static void assertChange(List<String> hints, int from, String before, String after, int change) {
    assertChange(hints, from, before, after, change, hints.size());
  }

  /** A player who presses something in one step and lets it go in the next. */
  private static IntConsumer at(int step, Runnable press, Runnable release) {
    return now -> {
      if (now == step) {
        press.run();
      } else if (now == step + 1) {
        release.run();
      }
    };
  }

  private void run(int steps, IntConsumer player) {
    for (int i = 0; i < steps; i++) {
      player.accept(i);
      this.engine.runTicks(1);
    }
  }

  /** Opens the screen (its first step included) over a new game, with nothing pressed. */
  private void open(boolean naming) {
    release();
    this.input.keyUp(KeyEvent.VK_CONTROL);
    this.input.keyUp(KeyEvent.VK_F);
    this.input.keyUp(KeyEvent.VK_X);
    this.input.keyUp(KeyEvent.VK_ENTER);
    this.input.gamepadButton(0, Gamepad.BUTTON_RIGHT_BUMPER, false);
    this.input.gamepadButton(0, Gamepad.BUTTON_A, false);
    this.input.gamepadAxis(0, Gamepad.AXIS_RIGHT_TRIGGER, 0f);
    this.engine.states().clear();
    final var play = new PlayState(this.game);
    this.engine.states().push(play);
    this.engine.runTicks(1);
    this.engine.states().push(new GameOverState(this.game, play, naming ? this.score++ : 0, 1,
        this.game.options().difficulty, false, GameEvent.Cause.ROCK));
    this.engine.runTicks(1); // the screen opens and takes its first step
    assertEquals(naming, naming());
    ((StringBuilder) field(state(), "name")).setLength(0); // not the name saved in the scene before
  }

  /** Clicks, and tells whether that saved the name or started a game. */
  private boolean clickCounts(boolean wasNaming) {
    release(); // of a button held: a click is a new press
    press();
    this.engine.runTicks(1);
    release();
    if (wasNaming) {
      return !naming();
    }
    this.engine.runTicks(1); // a new game starts with the next step
    return state() instanceof PlayState;
  }

  private void press() {
    this.input.mouseButton(InputState.BUTTON_LEFT, true);
  }

  private void release() {
    this.input.mouseButton(InputState.BUTTON_LEFT, false);
  }

  private void key(short key, char c) {
    this.keyboard.keyPressed(KeyEvent.create(KeyEvent.EVENT_KEY_PRESSED, this, 0L, 0, key, key, c));
  }

  private void release(short key, char c) {
    this.keyboard.keyReleased(KeyEvent.create(KeyEvent.EVENT_KEY_RELEASED, this, 0L, 0, key, key, c));
  }

  private List<Op> draw() {
    final var ui = new Recording();
    assertInstanceOf(GameOverState.class, state()).draw(this.engine, ui, WIDTH, HEIGHT);
    return ui.ops;
  }

  private static String hint(List<Op> ops) {
    return ops.stream().filter(GameOverHintTest::isHint).map(Op::text).findFirst().orElse(null);
  }

  private static boolean isHint(Op op) {
    return op.text() != null && HINTS.contains(op.text());
  }

  private Object state() {
    return this.engine.states().current();
  }

  private boolean naming() {
    return (boolean) field(assertInstanceOf(GameOverState.class, state()), "naming");
  }

  private static Object field(Object o, String name) {
    try {
      final var f = o.getClass().getDeclaredField(name);
      f.setAccessible(true);
      return f.get(o);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }
}
