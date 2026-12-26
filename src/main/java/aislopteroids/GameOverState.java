package aislopteroids;

import java.util.HashSet;
import java.util.Set;

import com.jogamp.newt.event.KeyEvent;

import aislopteroids.model.Difficulty;
import aislopteroids.model.GameEvent;
import engine.core.Engine;
import engine.core.GameState;
import engine.input.Gamepad;
import engine.input.InputState;
import engine.render.UiCanvas;

/**
 * Over the finished game (whose rocks keep drifting): the score, what destroyed the last ship, and the difficulty's table of the ten best. A score
 * that makes the table first asks for a name (typed, Enter to save; the last name is offered). Then Enter or a click
 * plays again, and Q goes back to the title screen. A click and the gamepad's A also fire, so they count only once the
 * player has stopped firing for a second ({@link #QUIET}), and the hints offer a click only then; Enter and Start always
 * do.
 */
final class GameOverState implements GameState {
  /** Seconds without any fire input before a click or A counts. */
  static final float QUIET = 1f;
  private final AISlopTeroidsGame game;
  private final PlayState play;
  private final int score;
  private final int wave;
  private final Difficulty difficulty;
  private final boolean custom;
  /** What destroyed the last ship, or null if not known. */
  private final GameEvent.Cause lostTo;
  private Clicks clicks;
  private float time;
  private HighScores table;
  /** Typing a name for the table. */
  private boolean naming;
  private final StringBuilder name = new StringBuilder();
  /** The row of this game in the table, or -1. */
  private int rank = -1;
  private float savedAt = -10f;
  /** Seconds since a fire input was last pressed or held, from the start of this screen at the earliest. */
  private float quiet;
  /** Seconds the last step took, to tell what a click in the next one would do. */
  private float step;
  /** Keys (as upper-case characters) held since before this screen: their auto-repeat is not typing. */
  private final Set<Character> held = new HashSet<>();

  GameOverState(AISlopTeroidsGame game, PlayState play, int score, int wave, Difficulty difficulty, boolean custom,
      GameEvent.Cause lostTo) {
    this.game = game;
    this.play = play;
    this.score = score;
    this.wave = wave;
    this.difficulty = difficulty;
    this.custom = custom;
    this.lostTo = lostTo;
  }

  /** The line under the score, e.g. "Last ship: hit by a rock". */
  static String lastShip(GameEvent.Cause cause) {
    return "Last ship: " + cause.text;
  }

  @Override
  public void enter(Engine engine) {
    this.clicks = new Clicks(engine.input());
    this.table = this.game.highScores(this.difficulty);
    this.naming = !this.custom && this.table.rankFor(this.score) >= 0;
    this.name.append(this.game.lastName());
    engine.input().consumeTypedText(); // what was typed while playing (W, A, S, D...) is not a name
    for (char key = 0; key <= '_'; key++) { // key codes of what can be typed are the upper-case characters
      if ((key == '\b' || HighScores.allowed(key)) && engine.input().isKeyDown((short) key)) {
        this.held.add(key);
      }
    }
  }

  @Override
  public void update(Engine engine, double dt) {
    final boolean first = this.time == 0f;
    this.step = (float) dt;
    this.time += this.step;
    this.play.drift(engine, (float) dt);
    final var input = engine.input();
    final boolean clicked = clickedAfterQuiet(input, (float) dt);
    final boolean start = input.wasKeyPressed(KeyEvent.VK_ENTER) || padPressed(input, Gamepad.BUTTON_START);
    if (this.naming) {
      boolean done = false;
      for (char c : typed(input, first).toCharArray()) {
        if (c == '\b') {
          if (!this.name.isEmpty()) {
            this.name.setLength(this.name.length() - 1);
          }
        } else if (c == '\n') {
          done = true;
        } else if (HighScores.allowed(c) && this.name.length() < HighScores.MAX_NAME) {
          this.name.append(c);
        }
      }
      // Enter, a click, or (on a gamepad, which cannot type) Start or A
      if (shownLongEnough(this.time) && (done || clicked || start)) {
        this.rank = this.game.recordScore(this.difficulty, this.name.toString(), this.score, this.wave);
        this.table = this.game.highScores(this.difficulty);
        this.naming = false;
        this.savedAt = this.time;
      }
      return;
    }
    if (!shownLongEnough(this.time)) {
      return; // the key or click that ended the game (or saved the name) does not also start the next one
    }
    if (start || clicked) {
      engine.states().clear();
      engine.states().push(new PlayState(this.game));
    } else if (input.wasActionPressed("quit")) {
      engine.captureMouse(false);
      engine.states().clear();
      engine.states().push(new TitleState(this.game));
    }
  }

  /** Whether there was a click or a press of the gamepad's A, with a quiet second before it. Call once per step. */
  private boolean clickedAfterQuiet(InputState input, float dt) {
    final boolean pressed = this.clicks.clicked() | padPressed(input, Gamepad.BUTTON_A);
    final boolean wasQuiet = quietLongEnough(dt);
    final boolean firing = pressed || input.isMouseDown(InputState.BUTTON_LEFT) || input.isActionDown("fire")
        || input.wasActionPressed("fire");
    this.quiet = firing ? 0f : this.quiet + dt;
    return pressed && wasQuiet;
  }

  /** Whether nothing was fired for {@link #QUIET} before a step of this length. */
  private boolean quietLongEnough(float dt) {
    return this.quiet > QUIET - dt / 2f; // half a step of tolerance: the steps' sum is not exact
  }

  /** Whether, at this time, the name can be saved or (once there is none to type) the next game started. */
  private boolean shownLongEnough(float at) {
    return this.naming ? at > 0.8f : at >= 1.5f && at - this.savedAt >= 0.6f;
  }

  /** Whether a click in the next step would save the name or start the next game. */
  private boolean clickWouldCount() {
    return quietLongEnough(this.step) && shownLongEnough(this.time + this.step);
  }

  private static boolean padPressed(InputState input, int button) {
    for (int i = 0; i < InputState.MAX_GAMEPADS; i++) {
      if (input.gamepad(i).wasButtonPressed(button)) {
        return true;
      }
    }
    return false;
  }

  /**
   * The text typed since the last step, without the auto-repeat of keys held since before this screen.
   *
   * @param first the screen's first step: a key pressed in it was already down when the screen opened
   */
  private String typed(InputState input, boolean first) {
    final var text = input.consumeTypedText();
    if (this.held.isEmpty()) {
      return text;
    }
    final var out = new StringBuilder();
    final Set<Character> again = new HashSet<>(); // let go and pressed again within this step
    for (int i = text.length() - 1; i >= 0; i--) {
      final char key = Character.toUpperCase(text.charAt(i));
      // of a key pressed again only the last character is new: repeats start much later than a step
      if (!this.held.contains(key) || !first && input.wasKeyPressed((short) key) && again.add(key)) {
        out.append(text.charAt(i));
      }
    }
    this.held.removeIf(key -> {
      final short code = (short) key.charValue();
      return !input.isKeyDown(code) || !first && input.wasKeyPressed(code);
    });
    return out.reverse().toString();
  }

  @Override
  public void draw(Engine engine, UiCanvas ui, int width, int height) {
    Hud.screen(width, height);
    Hud.dim(ui, width, height, Math.min(0.55f, this.time * 0.35f));
    float y = height * 0.1f;
    Hud.centered(ui, "GAME OVER", width, y, 3.2f, 1f, 0.35f, 0.3f, 1f);
    y += Hud.lineHeight(ui, 3.2f) + 6f;
    Hud.centered(ui, "Score  " + this.score + "      wave " + this.wave + "      " + this.difficulty.label, width, y,
        1.6f, 1f, 1f, 1f, 1f);
    y += Hud.lineHeight(ui, 1.6f) + 6f;
    if (this.lostTo != null) {
      Hud.centered(ui, lastShip(this.lostTo), width, y, 1.2f, 1f, 0.75f, 0.6f, 1f);
      y += Hud.lineHeight(ui, 1.2f);
    }
    y += 16f;
    final float blink = 0.6f + 0.4f * (float) Math.sin(this.time * 4f);

    if (this.naming) {
      final int place = this.table.rankFor(this.score) + 1;
      Hud.centered(ui, place == 1 ? "NEW BEST SCORE!" : "A PLACE IN THE TABLE: #" + place, width, y, 2f, 0.95f,
          0.85f, 0.45f, 1f);
      y += Hud.lineHeight(ui, 2f) + 16f;
      final var cursor = (this.time * 2f) % 1f < 0.5f ? "_" : " ";
      Hud.centered(ui, "Your name:  " + this.name + cursor, width, y, 1.8f, 1f, 1f, 1f, 1f);
      y += Hud.lineHeight(ui, 1.8f) + 14f;
      Hud.centered(ui, clickWouldCount() ? "Type your name, then Enter (or click) to save it"
          : "Type your name, then Enter to save it", width, y, 1.1f, 0.8f, 0.8f, 0.85f, blink);
      return;
    }

    if (this.custom) {
      Hud.centered(ui, "Custom tuning: this game does not go in the table", width, y, 1.2f, 1f, 0.75f, 0.3f, 1f);
      y += Hud.lineHeight(ui, 1.2f) + 10f;
    } else if (this.rank == 0) {
      Hud.centered(ui, "New best score!", width, y, 1.6f, 0.95f, 0.85f, 0.45f, 1f);
      y += Hud.lineHeight(ui, 1.6f) + 10f;
    }
    Hud.centered(ui, "BEST ON " + this.difficulty.label.toUpperCase(java.util.Locale.ROOT), width, y, 1.2f, 0.6f,
        0.85f, 1f, 1f);
    y += Hud.lineHeight(ui, 1.2f) + 8f;
    if (this.table.entries().isEmpty()) {
      Hud.centered(ui, "No scores yet", width, y, 1.1f, 0.75f, 0.75f, 0.8f, 1f);
      y += Hud.lineHeight(ui, 1.1f) + 3f;
    } else {
      final float scale = 1.15f;
      y = Hud.scoreRows(ui, this.table.entries(), 0, HighScores.SIZE, this.rank, (width - Hud.tableWidth(scale)) / 2f,
          y, scale);
    }
    if (this.time > 1.5f) {
      Hud.centered(ui, (clickWouldCount() ? "Enter or click" : "Enter") + ": play again      Q: title screen", width,
          Math.max(y + 18f, height * 0.88f), 1.3f, 1f, 1f, 1f, blink);
    }
  }
}
