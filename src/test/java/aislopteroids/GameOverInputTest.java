package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.jogamp.newt.event.InputEvent;
import com.jogamp.newt.event.KeyEvent;

import aislopteroids.model.GameEvent;
import aislopteroids.model.World;
import engine.core.Engine;
import engine.core.EngineConfig;
import engine.input.Gamepad;
import engine.input.InputListener;
import engine.input.InputState;
import engine.messaging.MessageService;

/**
 * The game-over screen against a player who is still firing and thrusting when the last ship is lost: the whole game
 * on the engine without a window, with keys going through the engine's own window listener (auto-repeat too).
 */
class GameOverInputTest {
  private static final int STEPS_PER_SECOND = 60;

  @TempDir
  Path userDir;
  private Engine engine;
  private AISlopTeroidsGame game;
  private InputState input;
  private InputListener keyboard;
  /** The game that was lost last. */
  private PlayState lost;

  @BeforeEach
  void start() {
    System.setProperty("engine.userDir", this.userDir.toString());
    this.game = new AISlopTeroidsGame();
    this.engine = new Engine(EngineConfig.load("application.properties"), this.game);
    this.engine.startHeadless();
    this.input = this.engine.input();
    this.keyboard = new InputListener(new MessageService(), this.input);
  }

  @AfterEach
  void stop() {
    this.engine.stop();
    System.clearProperty("engine.userDir");
  }

  @Test
  void clicksWhileStillFiringNeitherSaveTheNameNorStartAGame() {
    play();
    loseWith(500);
    final var over = clickFiveTimesASecond(4);
    assertSame(over, state(), "still the same game-over screen");
    assertTrue(naming(), "the name entry is still open");
    assertEquals(0, saved(), "nothing is saved");

    this.engine.runTicks(STEPS_PER_SECOND);
    click();
    assertFalse(naming(), "one click after a quiet second saves the name");
    assertEquals(1, saved());

    this.engine.runTicks(STEPS_PER_SECOND * 3 / 4);
    click();
    assertSame(over, state(), "the click that saved starts the quiet second again");
    this.engine.runTicks(STEPS_PER_SECOND);
    click();
    assertNewGame();
  }

  @Test
  void clicksWhileStillFiringDoNotSkipTheResult() {
    play();
    loseWith(0);
    final var over = clickFiveTimesASecond(4);
    assertSame(over, state(), "still the result screen");
    assertFalse(naming(), "a score of 0 is not in the table");
    this.engine.runTicks(STEPS_PER_SECOND);
    click();
    assertNewGame();
  }

  @Test
  void theQuietSecondCountsFromTheGameOverScreenAtTheEarliest() {
    play();
    this.engine.runTicks(2 * STEPS_PER_SECOND); // quiet, but before the end of the game
    loseWith(500);
    this.engine.runTicks(STEPS_PER_SECOND * 9 / 10);
    click();
    assertTrue(naming());
    this.engine.runTicks(STEPS_PER_SECOND);
    click();
    assertFalse(naming());
  }

  @Test
  void aQuietSecondDoesNotShortenTheResultScreen() {
    play();
    loseWith(0);
    final var over = state();
    this.engine.runTicks(STEPS_PER_SECOND * 5 / 4);
    click();
    assertSame(over, state(), "1.25 s after the end of the game is too early");
    this.engine.runTicks(STEPS_PER_SECOND / 2);
    click();
    assertSame(over, state(), "and that click starts the quiet second again");
    this.engine.runTicks(STEPS_PER_SECOND);
    click();
    assertNewGame();
  }

  @Test
  void everythingBoundToFireHoldsTheScreen() {
    play();
    this.input.gamepadConnected(0, "test pad");
    loseWith(500);
    holdThenClick("the left button", () -> this.input.mouseButton(InputState.BUTTON_LEFT, true),
        () -> this.input.mouseButton(InputState.BUTTON_LEFT, false));
    holdThenClick("Ctrl", () -> this.input.keyDown(KeyEvent.VK_CONTROL), () -> this.input.keyUp(KeyEvent.VK_CONTROL));
    holdThenClick("F", () -> this.input.keyDown(KeyEvent.VK_F), () -> this.input.keyUp(KeyEvent.VK_F));
    holdThenClick("RB", () -> this.input.gamepadButton(0, Gamepad.BUTTON_RIGHT_BUMPER, true),
        () -> this.input.gamepadButton(0, Gamepad.BUTTON_RIGHT_BUMPER, false));
    holdThenClick("RT", () -> this.input.gamepadAxis(0, Gamepad.AXIS_RIGHT_TRIGGER, 1f),
        () -> this.input.gamepadAxis(0, Gamepad.AXIS_RIGHT_TRIGGER, 0f));
    holdThenClick("A", () -> this.input.gamepadButton(0, Gamepad.BUTTON_A, true),
        () -> this.input.gamepadButton(0, Gamepad.BUTTON_A, false));
    this.engine.runTicks(STEPS_PER_SECOND);
    click();
    assertFalse(naming());
  }

  /** Holds a fire input for longer than a second; a click soon after letting go does nothing. */
  private void holdThenClick(String what, Runnable press, Runnable release) {
    press.run();
    this.engine.runTicks(STEPS_PER_SECOND * 3 / 2);
    release.run();
    this.engine.runTicks(STEPS_PER_SECOND / 2);
    click();
    assertTrue(naming(), "held: " + what);
  }

  @Test
  void theGamepadsAButtonWaitsForAQuietSecondToo() {
    play();
    this.input.gamepadConnected(0, "test pad");
    loseWith(500);
    final var over = state();
    for (int i = 0; i < 20; i++) {
      press(Gamepad.BUTTON_A);
      this.engine.runTicks(10);
    }
    assertSame(over, state());
    assertTrue(naming());
    this.engine.runTicks(STEPS_PER_SECOND);
    press(Gamepad.BUTTON_A);
    assertFalse(naming());
    this.engine.runTicks(STEPS_PER_SECOND);
    press(Gamepad.BUTTON_A);
    assertNewGame();
  }

  @Test
  void enterWorksWhileStillFiring() {
    play();
    loseWith(500);
    this.input.mouseButton(InputState.BUTTON_LEFT, true);
    this.engine.runTicks(STEPS_PER_SECOND);
    tap(KeyEvent.VK_ENTER, '\r');
    assertFalse(naming());
    assertEquals(1, saved());
    this.engine.runTicks(STEPS_PER_SECOND * 7 / 10); // 1.5 s after the end, 0.6 s after saving
    tap(KeyEvent.VK_ENTER, '\r');
    assertNewGame();
  }

  @Test
  void startAndBackWorkWhileStillFiring() {
    play();
    this.input.gamepadConnected(0, "test pad");
    loseWith(500);
    this.input.gamepadButton(0, Gamepad.BUTTON_RIGHT_BUMPER, true);
    this.engine.runTicks(STEPS_PER_SECOND);
    press(Gamepad.BUTTON_START);
    assertFalse(naming());
    this.engine.runTicks(STEPS_PER_SECOND * 7 / 10);
    press(Gamepad.BUTTON_START);
    assertNewGame();

    loseWith(0);
    this.engine.runTicks(STEPS_PER_SECOND * 8 / 5);
    press(Gamepad.BUTTON_BACK);
    this.engine.runTicks(1);
    assertInstanceOf(TitleState.class, state());
  }

  @Test
  void qLeavesTheResultWhileStillFiring() {
    play();
    this.input.mouseButton(InputState.BUTTON_LEFT, true);
    loseWith(0);
    this.engine.runTicks(STEPS_PER_SECOND * 8 / 5);
    tap(KeyEvent.VK_Q, 'q');
    this.engine.runTicks(1);
    assertInstanceOf(TitleState.class, state());
  }

  @Test
  void aThrustKeyStillHeldDoesNotTypeIntoTheName() {
    this.game.recordScore(this.game.options().difficulty, "ANNA", 100, 1); // the name offered
    play();
    key(KeyEvent.VK_W, 'w', false);
    repeat(KeyEvent.VK_W, 'w', STEPS_PER_SECOND);
    loseWith(500);
    repeat(KeyEvent.VK_W, 'w', 2 * STEPS_PER_SECOND);
    assertEquals("ANNA", name());
    tap(KeyEvent.VK_X, 'x');
    assertEquals("ANNAx", name(), "other keys type at once");
    repeat(KeyEvent.VK_W, 'w', 10);
    key(KeyEvent.VK_W, 'w', true); // the last repeat and the release in one step
    this.keyboard.keyReleased(event(KeyEvent.EVENT_KEY_RELEASED, KeyEvent.VK_W, 'w', false));
    this.engine.runTicks(1);
    assertEquals("ANNAx", name());
    key(KeyEvent.VK_W, 'w', false);
    this.engine.runTicks(20);
    assertEquals("ANNAxw", name(), "pressed again, it types");
    key(KeyEvent.VK_W, 'w', true);
    this.engine.runTicks(1);
    assertEquals("ANNAxww", name(), "and repeats, as usual");
  }

  @Test
  void aKeyPressedAsTheGameEndsIsHeldToo() {
    play();
    end(500);
    key(KeyEvent.VK_W, 'w', false); // seen by the very step that opens the screen
    repeat(KeyEvent.VK_W, 'w', STEPS_PER_SECOND);
    assertEquals("", name());
  }

  @Test
  void aHeldKeyLetGoAndPressedAgainWithinAStepTypesOnce() {
    play();
    key(KeyEvent.VK_W, 'w', false);
    loseWith(500);
    this.engine.runTicks(5);
    key(KeyEvent.VK_W, 'w', true);
    this.keyboard.keyReleased(event(KeyEvent.EVENT_KEY_RELEASED, KeyEvent.VK_W, 'w', false));
    key(KeyEvent.VK_W, 'w', false);
    this.engine.runTicks(1);
    assertEquals("w", name());
  }

  @Test
  void aBackspaceStillHeldKeepsTheOfferedName() {
    this.game.recordScore(this.game.options().difficulty, "ANNA", 100, 1);
    play();
    key(KeyEvent.VK_BACK_SPACE, '\b', false);
    loseWith(500);
    repeat(KeyEvent.VK_BACK_SPACE, '\b', STEPS_PER_SECOND);
    assertEquals("ANNA", name());
  }

  // ----- the game

  private void play() {
    this.engine.states().clear();
    this.engine.states().push(new PlayState(this.game));
    this.engine.runTicks(10);
  }

  /** Loses the last ship with this score; the game-over screen opens in the next step. */
  private void end(int score) {
    this.lost = assertInstanceOf(PlayState.class, state());
    try {
      final var world = (World) field(this.lost, "world");
      set(world, "score", score);
      set(world, "lives", 1);
      final var destroy = World.class.getDeclaredMethod("destroyShip", GameEvent.Cause.class);
      destroy.setAccessible(true);
      destroy.invoke(world, GameEvent.Cause.ROCK);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
    this.engine.runTicks(1);
    assertSame(this.lost, state());
  }

  private void loseWith(int score) {
    end(score);
    this.engine.runTicks(1);
    assertEquals(score > 0, naming());
  }

  private Object state() {
    return this.engine.states().current();
  }

  private void assertNewGame() {
    this.engine.runTicks(1);
    assertInstanceOf(PlayState.class, state());
    assertNotSame(this.lost, state(), "a new game");
  }

  private boolean naming() {
    return (boolean) field(assertInstanceOf(GameOverState.class, state()), "naming");
  }

  private String name() {
    return field(assertInstanceOf(GameOverState.class, state()), "name").toString();
  }

  /** How many games are in the table. */
  private int saved() {
    return this.game.highScores(this.game.options().difficulty).entries().size();
  }

  // ----- the player

  private Object clickFiveTimesASecond(int seconds) {
    final var over = assertInstanceOf(GameOverState.class, state());
    for (int i = 0; i < 5 * seconds; i++) {
      click();
      this.engine.runTicks(STEPS_PER_SECOND / 5 - 2);
    }
    return over;
  }

  /** A click: down for one step, up for one. */
  private void click() {
    this.input.mouseButton(InputState.BUTTON_LEFT, true);
    this.engine.runTicks(1);
    this.input.mouseButton(InputState.BUTTON_LEFT, false);
    this.engine.runTicks(1);
  }

  private void press(int padButton) {
    this.input.gamepadButton(0, padButton, true);
    this.engine.runTicks(1);
    this.input.gamepadButton(0, padButton, false);
    this.engine.runTicks(1);
  }

  private void tap(short key, char c) {
    key(key, c, false);
    this.engine.runTicks(1);
    this.keyboard.keyReleased(event(KeyEvent.EVENT_KEY_RELEASED, key, c, false));
    this.engine.runTicks(1);
  }

  /** The window's repeats of a held key (30 a second) for this many steps. */
  private void repeat(short key, char c, int steps) {
    for (int i = 0; i < steps; i += 2) {
      key(key, c, true);
      this.engine.runTicks(2);
    }
  }

  private void key(short key, char c, boolean autoRepeat) {
    this.keyboard.keyPressed(event(KeyEvent.EVENT_KEY_PRESSED, key, c, autoRepeat));
  }

  private KeyEvent event(short type, short key, char c, boolean autoRepeat) {
    return KeyEvent.create(type, this, 0L, autoRepeat ? InputEvent.AUTOREPEAT_MASK : 0, key, key, c);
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

  private static void set(Object o, String name, int value) throws ReflectiveOperationException {
    final var f = o.getClass().getDeclaredField(name);
    f.setAccessible(true);
    f.setInt(o, value);
  }
}
