package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import aislopteroids.Markers.Kind;
import aislopteroids.Markers.Tag;
import engine.render.UiCanvas;
import engine.render.UiFont;

/** The labels of markers close together make room for each other, the most urgent first, without flickering. */
class MarkersTest {
  /** A label as drawn: its text, its whole backing (x, y, w, h), and how strong the backing is. */
  private record Label(String text, float[] box, float backing) {
  }

  /** Keeps the labels drawn, in order; a character is half the font's size wide, a line 1.25 times its size high. */
  private static final class Recording implements UiCanvas {
    final List<Label> labels = new ArrayList<>();
    private float[] backing;
    /** Whether something else than a label was drawn after the first label. */
    boolean cutThrough;

    @Override
    public void drawRect(float x, float y, float w, float h, float r, float g, float b, float a) {
      if (b == 0.03f) {
        this.backing = new float[] { x, y, w, h, a };
      } else if (!this.labels.isEmpty() && w != Hud.pip()) {
        this.cutThrough = true;
      }
    }

    @Override
    public void drawText(UiFont font, String text, float x, float y, float scale, float r, float g, float b, float a) {
      if (r > 0f) { // not the shadow
        this.labels.add(new Label(text, new float[] { this.backing[0], this.backing[1], this.backing[2],
            this.backing[3] }, this.backing[4]));
      }
    }

    @Override
    public float textWidth(UiFont font, String text, float scale) {
      return text.length() * font.size() / 2f * scale;
    }

    @Override
    public float lineHeight(UiFont font, float scale) {
      return font.size() * 1.25f * scale;
    }

    float[] box(String text) {
      return this.labels.stream().filter(l -> l.text().equals(text)).findFirst().orElseThrow().box();
    }
  }

  private static final int[][] SCREENS = { { 1280, 720 }, { 2560, 1440 } };
  private static final float FOV = 70f;
  private static final Quaternionf AHEAD = new Quaternionf();
  private static final float[] RED = { 1f, 0.1f, 0.1f };
  /** Texts as in the game: a threat's, the enemy's (with pips) and a rock's. */
  private static final Tag THREAT = new Tag("a", Kind.THREAT, 0.8f, "ROCK 0.8 s", 0, RED, 1f);
  private static final Tag LATER = new Tag("b", Kind.THREAT, 1.2f, "SHOT 1.2 s", 0, RED, 1f);
  private static final Tag ENEMY = new Tag("c", Kind.ENEMY, 0f, "ENEMY 60 m", 3, RED, 1f);
  private static final Tag ROCK = new Tag("d", Kind.ROCK, 0f, "ROCK 90 m", 0, RED, 1f);
  private static final Tag FADED = new Tag("c", Kind.ENEMY, 0f, "ENEMY 230 m", 3, RED, 0.5f);

  private int width = 1280;
  private int height = 720;
  private Markers markers = new Markers();
  private Recording ui = new Recording();
  private float time;

  @AfterEach
  void usualScreen() {
    Hud.screen(1280, 720);
  }

  private void screen(int[] size) {
    this.width = size[0];
    this.height = size[1];
    Hud.screen(this.width, this.height);
    this.markers = new Markers();
    this.ui = new Recording();
  }

  /** The way to something seen {@code x, y} pixels (at 720p) from the middle of the screen. */
  private static Vector3f at(float x, float y, float distance) {
    final float f = (float) Math.tan(Math.toRadians(FOV) / 2) / 360f;
    final var to = new Vector3f(x * f, -y * f, -1f);
    return to.mul(distance / to.length());
  }

  private void add(Tag tag, float x, float y, float distance) {
    assertTrue(this.markers.brackets(this.ui, this.width, this.height, at(x, y, distance), AHEAD, FOV, tag));
  }

  private void arrow(Tag tag, double degrees) {
    final double a = Math.toRadians(degrees);
    this.markers.arrow(this.ui, this.width, this.height, new Vector3f((float) Math.cos(a), (float) -Math.sin(a), 5f),
        AHEAD, tag);
  }

  private Recording draw() {
    final var drawn = this.ui;
    this.markers.draw(drawn, this.time);
    this.ui = new Recording();
    return drawn;
  }

  /** The four places next to brackets, from the acceptance criteria and not from the game: below, above, beside. */
  private float[][] places(float x, float y, float distance, float w, float h) {
    final float z = Hud.zoom();
    final float cx = this.width / 2f + x * z;
    final float cy = this.height / 2f + y * z;
    final float s = Hud.bracketsHalfSize(distance) + 2f * z;
    final float left = Math.max(0f, Math.min(this.width - w, cx - w / 2f));
    return new float[][] { { left, cy + s, w, h }, { left, cy - s - h, w, h }, { cx + s, cy - h / 2f, w, h },
        { cx - s - w, cy - h / 2f, w, h } };
  }

  /** Which of the {@link #places} a label is at: 0 below, 1 above, 2 right, 3 left; it must be one of them. */
  private int place(float[] box, float x, float y, float distance) {
    final float[][] places = places(x, y, distance, box[2], box[3]);
    for (int i = 0; i < places.length; i++) {
      if (Math.abs(places[i][0] - box[0]) < 0.01f * Hud.zoom()
          && Math.abs(places[i][1] - box[1]) < 0.01f * Hud.zoom()) {
        return i;
      }
    }
    throw new AssertionError("not next to its brackets");
  }

  private boolean onScreen(float[] box) {
    return box[0] >= 0f && box[1] >= 0f && box[0] + box[2] <= this.width && box[1] + box[3] <= this.height;
  }

  private static boolean overlap(float[] a, float[] b) {
    return a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3];
  }

  private static boolean anyOverlap(Recording drawn) {
    for (int i = 0; i < drawn.labels.size(); i++) {
      for (int j = 0; j < i; j++) {
        if (overlap(drawn.labels.get(i).box(), drawn.labels.get(j).box())) {
          return true;
        }
      }
    }
    return false;
  }

  /** Whether three labels could be put next to their brackets, whole on screen, without covering each other. */
  private boolean room(List<float[][]> places) {
    for (float[] a : places.get(0)) {
      for (float[] b : places.get(1)) {
        for (float[] c : places.get(2)) {
          if (onScreen(a) && onScreen(b) && onScreen(c) && !overlap(a, b) && !overlap(a, c) && !overlap(b, c)) {
            return true;
          }
        }
      }
    }
    return false;
  }

  @Test
  void twoOrThreeLabelsNeverOverlapWhileThereIsRoomForThem() {
    final Tag[] tags = { THREAT, LATER, ENEMY, ROCK, FADED };
    for (int[] size : SCREENS) {
      final var random = new Random(110);
      int crowded = 0;
      for (int t = 0; t < 4000; t++) {
        screen(size);
        final float spread = random.nextFloat(5f, 100f);
        final float x = random.nextFloat(-590f, 590f);
        final float y = random.nextFloat(-310f, 310f);
        final int n = 2 + t % 2;
        final int first = random.nextInt(tags.length);
        final float[][] spots = new float[n][];
        for (int i = 0; i < n; i++) {
          spots[i] = new float[] { Math.clamp(x + random.nextFloat(-spread, spread), -600f, 600f),
              Math.clamp(y + random.nextFloat(-spread, spread), -320f, 320f), random.nextFloat(10f, 120f) };
          add(tags[(first + i) % tags.length], spots[i][0], spots[i][1], spots[i][2]);
        }
        final var drawn = draw();
        assertEquals(n, drawn.labels.size());
        final List<float[][]> places = new ArrayList<>();
        for (int i = 0; i < n; i++) {
          final float[] box = drawn.box(tags[(first + i) % tags.length].text());
          assertTrue(onScreen(box), "whole on screen");
          place(box, spots[i][0], spots[i][1], spots[i][2]); // next to its brackets, at the usual distance
          places.add(places(spots[i][0], spots[i][1], spots[i][2], box[2], box[3]));
        }
        if (anyOverlap(drawn)) {
          assertEquals(3, n, "two labels always have room");
          assertFalse(room(places), "there was room, try " + t);
          crowded++;
        }
      }
      assertTrue(crowded < 400, "mostly there is room: " + crowded);
    }
  }

  @Test
  void theMostUrgentGetsItsUsualPlaceFirst() {
    final List<Tag> byUrgency = List.of(THREAT, LATER, ENEMY, ROCK, FADED);
    for (int[] size : SCREENS) {
      for (int i = 0; i < byUrgency.size(); i++) {
        for (int j = i + 1; j < byUrgency.size(); j++) {
          for (boolean urgentLast : new boolean[] { false, true }) {
            screen(size);
            final var urgent = byUrgency.get(i);
            final var other = byUrgency.get(j);
            add(urgentLast ? other : urgent, 200f, 50f, 40f);
            add(urgentLast ? urgent : other, 200f, 50f, 40f);
            final var drawn = draw();
            assertEquals(0, place(drawn.box(urgent.text()), 200f, 50f, 40f), urgent + " before " + other);
            assertEquals(1, place(drawn.box(other.text()), 200f, 50f, 40f), other + " after " + urgent);
          }
        }
      }
    }
  }

  @Test
  void inACrowdTheMostUrgentIsOnTopAndWhole() {
    for (int[] size : SCREENS) {
      screen(size);
      for (int i = 9; i >= 0; i--) {
        add(new Tag("rock " + i, Kind.THREAT, i / 10f, "ROCK 0." + i + " s", 0, RED, 1f), 100f + i, 50f, 40f);
      }
      final var drawn = draw();
      assertFalse(drawn.cutThrough, "all brackets are below the labels");
      assertEquals("ROCK 0.0 s", drawn.labels.getLast().text(), "drawn last");
      assertEquals(0, place(drawn.box("ROCK 0.0 s"), 100f, 50f, 40f));
      int noPlace = 0;
      for (int i = 0; i < 10; i++) {
        final var label = drawn.labels.get(9 - i);
        assertEquals("ROCK 0." + i + " s", label.text(), "the more urgent, the later");
        final boolean covered = drawn.labels.subList(10 - i, 10).stream().anyMatch(o -> overlap(o.box(), label.box()));
        if (covered) {
          noPlace++;
          assertEquals(0, place(label.box(), 100f + i, 50f, 40f), "without a free place it is at its usual one");
        }
        final boolean covers = drawn.labels.subList(0, 9 - i).stream().anyMatch(o -> overlap(o.box(), label.box()));
        assertEquals(covers ? 0.94f : 0.65f, label.backing(), 0.01f, "no other text shows through");
      }
      assertEquals(6, noPlace, "four places, ten labels");
    }
  }

  @Test
  void labelsOfArrowsAndBracketsKeepClearOfEachOther() {
    for (int[] size : SCREENS) {
      for (int degrees = 0; degrees < 360; degrees += 5) {
        for (boolean arrowFirst : new boolean[] { true, false }) {
          screen(size);
          // brackets right where the arrow's label goes
          final float x = 250f * (float) Math.cos(Math.toRadians(degrees));
          final float y = 250f * (float) Math.sin(Math.toRadians(degrees)) - 20f;
          arrow(ENEMY, degrees);
          final float[] usual = draw().box(ENEMY.text());
          this.markers = new Markers();
          arrow(arrowFirst ? THREAT : ENEMY, degrees);
          add(arrowFirst ? ENEMY : THREAT, x, y, 100f);
          arrow(LATER, degrees + 3);
          final var drawn = draw();
          assertEquals(3, drawn.labels.size());
          assertFalse(anyOverlap(drawn), "at " + degrees);
          if (arrowFirst) {
            final float[] box = drawn.box(THREAT.text());
            assertEquals(usual[0] + usual[2] / 2f, box[0] + box[2] / 2f, usual[2], "the urgent one near its arrow");
          } else {
            assertEquals(0, place(drawn.box(THREAT.text()), x, y, 100f), "the urgent one at its usual place");
          }
        }
      }
    }
  }

  @Test
  void theSpaceBetweenStackedArrowLabelsGrowsWithTheWindow() {
    for (int[] size : SCREENS) {
      screen(size);
      arrow(THREAT, 90);
      arrow(LATER, 90);
      final var drawn = draw();
      final float[] outer = drawn.box(THREAT.text());
      final float[] inner = drawn.box(LATER.text());
      assertEquals(size[1] / 360f, outer[1] - inner[1] - inner[3], 1e-2f);
    }
  }

  @Test
  void labelsKeepClearOfTextsInTheMiddle() {
    for (int[] size : SCREENS) {
      screen(size);
      final float z = Hud.zoom();
      final float[] text = { this.width / 2f - 60f * z, this.height / 2f + 24f * z, 120f * z, 22f * z };
      for (float distance = 15f; distance < 150f; distance += 5f) {
        this.markers = new Markers();
        this.markers.keepClear(text[0], text[1], text[2], text[3]);
        add(THREAT, 0f, 0f, distance);
        final float[] box = draw().box(THREAT.text());
        assertFalse(overlap(box, text), "at " + distance + " m");
        final float[] usual = places(0f, 0f, distance, box[2], box[3])[0];
        final boolean away = usual[1] > text[1] + text[3] + 2f * z;
        assertEquals(away ? 0 : 1, place(box, 0f, 0f, distance), "at " + distance + " m");
        // no room next to its brackets: at its usual place all the same
        this.markers = new Markers();
        this.markers.keepClear(0f, 0f, this.width, this.height);
        add(THREAT, 0f, 0f, distance);
        assertArrayEquals(usual, draw().box(THREAT.text()), 1e-2f);
      }
    }
  }

  @Test
  void aMarkerByItselfKeepsItsUsualPlace() {
    for (int[] size : SCREENS) {
      for (float x = -590f; x <= 590f; x += 59f) {
        for (float y = -310f; y <= 310f; y += 31f) {
          screen(size);
          this.markers.keepClear(0f, 0f, 1f, 1f);
          add(ENEMY, x, y, 50f);
          final float[] box = draw().box(ENEMY.text());
          final float[] below = places(x, y, 50f, box[2], box[3])[0];
          assertEquals(onScreen(below) ? 0 : 1, place(box, x, y, 50f));
        }
      }
    }
  }

  @Test
  void aMovedLabelGoesBackAtOnceWhenItIsAloneAndAfterAWhileWhenItIsNot() {
    screen(SCREENS[0]);
    add(THREAT, 0f, 100f, 40f);
    add(ROCK, 0f, 100f, 40f);
    assertEquals(1, place(draw().box(ROCK.text()), 0f, 100f, 40f), "makes room");
    this.time += 0.01f;
    add(ROCK, 0f, 100f, 40f);
    assertEquals(0, place(draw().box(ROCK.text()), 0f, 100f, 40f), "alone");

    this.markers = new Markers();
    add(THREAT, 0f, 100f, 40f);
    add(ROCK, 0f, 100f, 40f);
    draw();
    for (int step = 1; step < 200; step++) {
      this.time += 1f / 60f;
      add(THREAT, 0f, 140f, 40f); // still near, but no longer in the way
      add(ROCK, 0f, 100f, 40f);
      final int place = place(draw().box(ROCK.text()), 0f, 100f, 40f);
      if (Math.abs(step - Markers.HOLD * 60f) > 2f) {
        assertEquals(step < Markers.HOLD * 60f ? 1 : 0, place, "after " + step + " steps");
      }
    }
  }

  @Test
  void labelsOfTargetsThatPassEachOtherDoNotFlicker() {
    final Tag[] tags = { THREAT, ENEMY, ROCK, LATER };
    for (int[] size : SCREENS) {
      for (int from = 0; from < 360; from += 15) {
        for (int to = 0; to < 360; to += 45) {
          for (float miss = -60f; miss <= 60f; miss += 20f) {
            pass(size, tags[(from / 15) % 4], tags[(from / 15 + 1) % 4], from, to, miss);
          }
        }
      }
    }
  }

  /** What happened to two labels: how often each changed its place, and in how many frames the first was away. */
  private record Passed(int first, int second, int away) {
    boolean calm() {
      return this.first <= 2 && this.second <= 2;
    }
  }

  /**
   * Lets two targets move steadily for 2 seconds: x, y at the start, and per second; how far away at the start and at
   * the end. The first is the more urgent one: it is "away" in a frame if its label is not at its usual place although
   * the other one had a place left then.
   */
  private Passed pass(Tag a, float[] moveA, float[] distanceA, Tag b, float[] moveB, float[] distanceB) {
    this.markers = new Markers();
    final int[] last = { -1, -1 };
    final int[] changes = new int[2];
    int away = 0;
    for (int step = 0; step < 120; step++) {
      this.time = step / 60f;
      final float ax = moveA[0] + moveA[2] * this.time;
      final float ay = moveA[1] + moveA[3] * this.time;
      final float ad = distanceA[0] + (distanceA[1] - distanceA[0]) * this.time / 2f;
      final float bx = moveB[0] + moveB[2] * this.time;
      final float by = moveB[1] + moveB[3] * this.time;
      final float bd = distanceB[0] + (distanceB[1] - distanceB[0]) * this.time / 2f;
      add(a, ax, ay, ad);
      add(b, bx, by, bd);
      final var drawn = draw();
      assertFalse(anyOverlap(drawn));
      final float[] boxA = drawn.box(a.text());
      final float[] boxB = drawn.box(b.text());
      assertTrue(onScreen(boxA) && onScreen(boxB));
      final int[] now = { place(boxA, ax, ay, ad), place(boxB, bx, by, bd) };
      for (int i = 0; i < 2; i++) {
        changes[i] += last[i] >= 0 && now[i] != last[i] ? 1 : 0;
        last[i] = now[i];
      }
      final float[][] places = places(ax, ay, ad, boxA[2], boxA[3]);
      final int usual = onScreen(places[0]) ? 0 : 1;
      if (now[0] != usual && Arrays.stream(places(bx, by, bd, boxB[2], boxB[3]))
          .anyMatch(p -> onScreen(p) && !overlap(p, places[usual]))) {
        away++;
      }
    }
    return new Passed(changes[0], changes[1], away);
  }

  private static float[] always(float distance) {
    return new float[] { distance, distance };
  }

  @Test
  void labelsDoNotJumpBackAndForthWhereBelowNoLongerFits() {
    final float[][][] passes = { { { 70f, 220f, -50f, -10f }, { 100f, 200f, 50f, 60f } },
        { { -50f, 160f, 40f, 80f }, { 80f, 220f, 0f, 50f } }, { { -20f, 300f, 0f, -30f }, { -10f, 180f, 40f, 70f } } };
    for (int[] size : SCREENS) {
      screen(size);
      for (float[][] pass : passes) {
        final var passed = pass(ENEMY, pass[0], always(40f), ROCK, pass[1], always(60f));
        assertTrue(passed.calm(), passed + " in " + Arrays.deepToString(pass));
        assertEquals(0, passed.away(), "the enemy's label at its usual place throughout");
      }
    }
  }

  @Test
  void theMostUrgentStaysAtItsUsualPlaceWhileAnotherPassesIt() {
    final var threat = new Tag("a", Kind.THREAT, 2.5f, "ROCK 2.5 s", 0, RED, 1f);
    for (int[] size : SCREENS) {
      screen(size);
      final var rockFirst = pass(threat, new float[] { -160f, 90f, 40f, -40f }, always(50f), ENEMY,
          new float[] { -90f, 10f, -60f, 150f }, always(60f));
      final var enemyFirst = pass(ENEMY, new float[] { 80f, 90f, 120f, -40f }, always(35f), ROCK,
          new float[] { 150f, 40f, -20f, 130f }, always(85f));
      for (var passed : List.of(rockFirst, enemyFirst)) {
        assertEquals(0, passed.away());
        assertEquals(0, passed.first(), "always below");
        assertTrue(passed.second() <= 2, passed.toString());
      }
    }
  }

  @Test
  void labelsDoNotFlickerAnywhereOnTheScreen() {
    final Tag[] tags = { THREAT, ENEMY, ROCK, LATER, FADED };
    final List<Tag> byUrgency = List.of(THREAT, LATER, ENEMY, ROCK, FADED);
    final int count = 10_000;
    for (int[] size : SCREENS) {
      for (boolean steadyDistance : new boolean[] { true, false }) {
        screen(size);
        final var random = new Random(8);
        final List<String> flickered = new ArrayList<>();
        final List<String> away = new ArrayList<>();
        for (int passes = 0; passes < count;) {
          final float x = random.nextFloat(-600f, 600f);
          final float y = random.nextFloat(-320f, 320f);
          final float[][] moves = new float[2][];
          for (int i = 0; i < 2; i++) { // both come close to x, y, each at its own time
            final float vx = random.nextFloat(-120f, 120f);
            final float vy = random.nextFloat(-120f, 120f);
            final float when = random.nextFloat(0f, 2f);
            moves[i] = new float[] { x + random.nextFloat(-50f, 50f) - vx * when,
                y + random.nextFloat(-40f, 40f) - vy * when, vx, vy };
          }
          if (!staysOnScreen(moves[0]) || !staysOnScreen(moves[1])) {
            continue;
          }
          final int one = random.nextInt(4);
          final int urgent = byUrgency.indexOf(tags[one]) < byUrgency.indexOf(tags[one + 1]) ? 0 : 1;
          final float[][] distances = new float[2][];
          for (int i = 0; i < 2; i++) {
            final float distance = random.nextFloat(15f, 150f);
            distances[i] = steadyDistance ? always(distance)
                : new float[] { distance, random.nextFloat(15f, 150f) };
          }
          final var passed = pass(tags[one + urgent], moves[urgent], distances[urgent], tags[one + 1 - urgent],
              moves[1 - urgent], distances[1 - urgent]);
          final String pass = passed + " in " + Arrays.deepToString(moves) + Arrays.deepToString(distances);
          if (!passed.calm()) {
            flickered.add(pass);
          }
          if (passed.away() > 0) {
            away.add(pass);
          }
          passes++;
        }
        assertTrue(flickered.size() <= count / 1000, () -> flickered.size() + " flickered: " + flickered);
        assertTrue(away.size() <= count / 10_000, () -> away.size() + " not at the usual place: " + away);
      }
    }
  }

  @Test
  void theMostUrgentOfThreeIsAtItsUsualPlaceInEveryFrameInWhichItCanBe() {
    final List<Tag> byUrgency = List.of(THREAT, LATER, ENEMY, ROCK, FADED);
    for (int[] size : SCREENS) {
      final var random = new Random(3);
      int left = 0;
      for (int pass = 0; pass < 500; pass++) {
        screen(size);
        final float z = Hud.zoom();
        final float[] message = { this.width / 2f - 90f * z, this.height / 2f + 24f * z, 180f * z, 22f * z };
        final int skip = random.nextInt(3);
        final float[][] moves = new float[3][];
        for (int i = 0; i < 3; i++) { // x, y, distance in the middle of the pass, and per second
          moves[i] = new float[] { random.nextFloat(-100f, 100f), random.nextFloat(-60f, 100f),
              random.nextFloat(30f, 120f), random.nextFloat(-120f, 120f), random.nextFloat(-120f, 120f),
              random.nextFloat(-15f, 15f) };
        }
        boolean wasAway = false;
        for (int step = 0; step < 120; step++) {
          this.time = step / 60f;
          this.markers.keepClear(message[0], message[1], message[2], message[3]);
          final float[][] at = new float[3][];
          for (int i = 0; i < 3; i++) {
            final float t = this.time - 1f;
            at[i] = new float[] { moves[i][0] + moves[i][3] * t, moves[i][1] + moves[i][4] * t,
                moves[i][2] + moves[i][5] * t };
            add(byUrgency.get(skip + i), at[i][0], at[i][1], at[i][2]);
          }
          final var drawn = draw();
          final List<float[][]> places = new ArrayList<>(); // clear of the message
          for (int i = 0; i < 3; i++) {
            final float[] box = drawn.box(byUrgency.get(skip + i).text());
            places.add(Arrays.stream(places(at[i][0], at[i][1], at[i][2], box[2], box[3]))
                .filter(p -> !overlap(p, message)).toArray(float[][]::new));
          }
          final float[] urgent = drawn.box(byUrgency.get(skip).text());
          final float[] usual = places(at[0][0], at[0][1], at[0][2], urgent[2], urgent[3])[0];
          final boolean away = place(urgent, at[0][0], at[0][1], at[0][2]) != 0;
          if (!overlap(usual, message) && room(List.of(new float[][] { usual }, places.get(1), places.get(2)))) {
            assertFalse(away, "pass " + pass + ", step " + step);
            assertFalse(anyOverlap(drawn), "pass " + pass + ", step " + step);
            left += wasAway ? 1 : 0;
          }
          wasAway = away;
        }
      }
      assertTrue(left > 100, "it came back from another place: " + left);
    }
  }

  private static boolean staysOnScreen(float[] move) {
    return Math.max(Math.abs(move[0]), Math.abs(move[0] + 2f * move[2])) < 600f
        && Math.max(Math.abs(move[1]), Math.abs(move[1] + 2f * move[3])) < 322f;
  }

  @Test
  void aMarkerLeftAloneGoesBackToItsUsualPlaceAtOnce() {
    for (int[] size : SCREENS) {
      for (int gone = 1; gone < 120; gone++) {
        screen(size);
        for (int step = 0; step <= gone; step++) {
          this.time = step / 60f;
          if (step < gone) {
            add(ENEMY, 10f + 60f * this.time, 260f + 10f * this.time, 40f);
          }
          final float x = -20f + 60f * this.time;
          final float y = 320f - 30f * this.time;
          add(ROCK, x, y, 60f);
          final float[] box = draw().box(ROCK.text());
          if (step == gone) {
            final boolean fits = onScreen(places(x, y, 60f, box[2], box[3])[0]);
            assertEquals(fits ? 0 : 1, place(box, x, y, 60f), "the enemy vanished at step " + gone);
          }
        }
      }
    }
  }

  /** Two targets, each going its way ({@code from}, {@code to} in degrees), pass each other within 2 seconds. */
  private void pass(int[] size, Tag a, Tag b, int from, int to, float miss) {
    screen(size);
    final int[] last = { -1, -1 };
    final int[] changes = new int[2];
    for (int step = 0; step < 120; step++) {
      this.time = step / 60f;
      final float way = 160f * (step / 119f - 0.5f);
      final float[][] at = {
          { way * (float) Math.cos(Math.toRadians(from)), way * (float) Math.sin(Math.toRadians(from)),
              60f - way / 8f },
          { miss + way * (float) Math.cos(Math.toRadians(to)), miss / 2f + way * (float) Math.sin(Math.toRadians(to)),
              40f + way / 8f } };
      add(a, at[0][0], at[0][1], at[0][2]);
      add(b, at[1][0], at[1][1], at[1][2]);
      final var drawn = draw();
      assertFalse(anyOverlap(drawn));
      for (int i = 0; i < 2; i++) {
        final int place = place(drawn.box((i == 0 ? a : b).text()), at[i][0], at[i][1], at[i][2]);
        changes[i] += last[i] >= 0 && place != last[i] ? 1 : 0;
        last[i] = place;
      }
    }
    assertTrue(changes[0] <= 2 && changes[1] <= 2, () -> changes[0] + " and " + changes[1] + " changes, from " + from
        + " and " + to + " degrees, missing by " + miss);
  }

  @Test
  void copiesOfOneThingAreToldApart() {
    screen(SCREENS[0]);
    final var copy = new Tag("c", Kind.ENEMY, 0f, "ENEMY 200 m", 3, RED, 1f);
    add(THREAT, 0f, 0f, 40f);
    add(ENEMY, 0f, 0f, 40f); // makes room
    add(copy, 300f, 0f, 40f); // does not
    draw();
    this.time += 0.01f;
    // flying through a wall lists them the other way round; the threat is just out of the way
    add(THREAT, 0f, 40f, 40f);
    add(copy, 300f, 0f, 40f);
    add(ENEMY, 0f, 0f, 40f);
    final var drawn = draw();
    assertEquals(1, place(drawn.box(ENEMY.text()), 0f, 0f, 40f), "stays");
    assertEquals(0, place(drawn.box(copy.text()), 300f, 0f, 40f));
  }
}
