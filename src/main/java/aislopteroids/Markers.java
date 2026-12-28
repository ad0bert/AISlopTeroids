package aislopteroids;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import engine.render.UiCanvas;

/**
 * The markers on screen: brackets around things in view and arrows at the edge to things out of view, whose labels make
 * room for each other. Every frame, add them all ({@link #brackets}, {@link #arrow}) and what their labels should keep
 * clear of ({@link #keepClear}), then {@link #draw} them.
 *
 * <p>
 * The most urgent label ({@link #URGENCY}) gets its usual place first; one whose usual place is taken goes to another
 * place next to its own brackets, or further inwards from its arrow. If none is free it goes to its usual place all the
 * same, below the more urgent labels.
 *
 * <p>
 * So that labels do not flicker, one that is not the most urgent stays where it is as long as it can. It goes back to
 * its usual place once nothing is near that any more, or it has been free for {@link #HOLD} seconds, and only if it can
 * stay there for a while as everything moves now; when it has to move, it prefers a place where it can stay
 * ({@link #lasts}). Where it would still move a third time within {@link #HOLD} seconds, more urgent labels give way to
 * it instead. A marker that is alone always has its label at its usual place.
 */
final class Markers {
  /** What is marked, the most urgent first. */
  enum Kind {
    THREAT, ENEMY, ROCK
  }

  /**
   * What a marker says of the thing it marks.
   *
   * @param source the thing itself: how its marker is known again in the next frame
   * @param seconds until it hits the ship (threats only)
   * @param pips how many pips follow the text (0 for none)
   * @param color red, green, blue
   * @param alpha how strongly the marker is drawn: below 1 for a copy beyond the arena's walls that fades
   */
  record Tag(Object source, Kind kind, float seconds, String text, int pips, float[] color, float alpha) {
  }

  /** Where a label can go; brackets have the first four, arrows the others (ever further inwards). */
  enum Place {
    BELOW, ABOVE, RIGHT, LEFT, INWARDS_0, INWARDS_1, INWARDS_2, INWARDS_3
  }

  private static final List<Place> INWARDS = List.of(Place.INWARDS_0, Place.INWARDS_1, Place.INWARDS_2,
      Place.INWARDS_3);

  /** A place for a label and its whole backing there (left, top, width, height). */
  private record Spot(Place place, float[] box) {
  }

  /**
   * How long, in seconds, the usual place of a moved label has to be free before the label goes back to it while others
   * are still near; it never goes back if that would be its third move within this time.
   */
  static final float HOLD = 2f;
  /** How far, in pixels at zoom 1, everything has to be from its usual place for a label to go back there at once. */
  private static final float FAR = 100f;
  /** The least space between labels, in pixels at zoom 1. */
  private static final float SPACE = 1f;
  /** How many labels in a row move on for another one that has no free place. */
  private static final int MOVES = 2;
  /** How strongly the backing of a label over a less urgent one is drawn: almost solid, so only one text shows. */
  private static final float OVER_ANOTHER = 1.45f;

  /** How far ahead, in seconds, {@link #lasts} looks, and in what steps. */
  private static final float AHEAD = 2f;
  private static final float AHEAD_STEP = 1f / 60f;

  /** The size of a marker's label (its text, its line and its pips), and of the screen it is on. */
  private record Size(float textWidth, float lineHeight, int pips, int width, int height) {
  }

  private static final class Marker {
    final Tag tag;
    final boolean arrow;
    /** Where it is, from {@link Hud#bracketsAt} or {@link Hud#arrowAt}, and when it was there. */
    final float[] at;
    float time;
    /** How fast each number of {@link #at} changes, per second. */
    final float[] speed;
    final Size size;
    /** Where its label can go, its usual place first. */
    final List<Spot> spots;
    /** The same in the order they are tried in, which depends on where the label was before. */
    final List<Spot> order;
    /** Where its label goes, or null while it is not placed yet. */
    Spot label;
    /** When its usual place was last taken. */
    float takenAt = Float.NEGATIVE_INFINITY;
    /** When its label last went to another place, and the time before that. */
    float changedAt = Float.NEGATIVE_INFINITY;
    float changedBefore = Float.NEGATIVE_INFINITY;
    /** Whether its label just left its usual place so that a less urgent one did not have to move again. */
    boolean gaveWay;
    /** Whether its label has to stay while others move for it. */
    boolean settled;

    Marker(Tag tag, boolean arrow, float[] at, Size size) {
      this.tag = tag;
      this.arrow = arrow;
      this.at = at;
      this.speed = new float[at.length];
      this.size = size;
      this.spots = arrow ? besideArrow(at, size) : besideBrackets(at, size);
      this.order = new ArrayList<>(this.spots);
    }

    /** Where its label can go {@code seconds} from now if it keeps moving as it does. */
    List<Spot> spotsIn(float seconds) {
      final float[] then = this.at.clone();
      for (int i = 0; i < then.length; i++) {
        then[i] += this.speed[i] * seconds;
      }
      return this.arrow ? besideArrow(then, this.size) : besideBrackets(then, this.size);
    }

    /** Takes over what the same marker in the frame before knew; this one is at {@code now}. */
    void follow(Marker last, float now) {
      this.takenAt = last.takenAt;
      this.changedAt = last.changedAt;
      this.changedBefore = last.changedBefore;
      this.gaveWay = last.gaveWay && now - last.changedAt < HOLD;
      final float dt = now - last.time;
      for (int i = 0; i < this.speed.length; i++) {
        this.speed[i] = dt > 0f ? (this.at[i] - last.at[i]) / dt : last.speed[i];
      }
    }

    Spot usual() {
      return this.spots.getFirst();
    }

    boolean moved() {
      return this.label != null && this.label != usual();
    }

    float distanceTo(Marker other) {
      return (float) Math.hypot(this.at[0] - other.at[0], this.at[1] - other.at[1]);
    }
  }

  /** Threats by the seconds left, then the enemy, then the last rocks; faded copies after all of them. */
  private static final Comparator<Marker> URGENCY = Comparator.<Marker, Boolean>comparing(m -> m.tag.alpha() < 1f)
      .thenComparing(m -> m.tag.kind()).thenComparing(m -> m.tag.seconds());

  /** The markers of this frame, and those of the one before (with where their labels were). */
  private List<Marker> markers = new ArrayList<>();
  private List<Marker> before = new ArrayList<>();
  /** What else is on screen that labels keep clear of. */
  private final List<float[]> texts = new ArrayList<>();

  /** Labels keep clear of this part of the screen in this frame, as far as they have room elsewhere. */
  void keepClear(float x, float y, float w, float h) {
    this.texts.add(new float[] { x, y, w, h });
  }

  /**
   * Marks something {@code toTarget} from the camera with brackets, if it is on screen (returns whether it is), as seen
   * with the camera's rotation {@code view}.
   */
  boolean brackets(UiCanvas ui, int width, int height, Vector3f toTarget, Quaternionf view, float fovDegrees, Tag tag) {
    final float[] at = Hud.bracketsAt(width, height, toTarget, view, fovDegrees);
    if (at == null) {
      return false;
    }
    this.markers.add(new Marker(tag, false, at, size(ui, width, height, tag)));
    return true;
  }

  private static Size size(UiCanvas ui, int width, int height, Tag tag) {
    return new Size(Hud.width(ui, tag.text(), 1f), Hud.lineHeight(ui, 1f), tag.pips(), width, height);
  }

  /** The places for a label next to brackets {@code at} a place from {@link Hud#bracketsAt}, the usual one first. */
  private static List<Spot> besideBrackets(float[] at, Size size) {
    final float half = Hud.bracketsHalfSize(Math.max(1f, at[2]));
    final float[] text = Hud.bracketsLabel(at[0], at[1], half, size.textWidth(), size.pips(), size.lineHeight(),
        size.width(), size.height());
    final float[] usual = Hud.labelBacking(text[0], text[1], size.textWidth(), size.pips(), size.lineHeight());
    // the backing keeps the same distance from the brackets on every side
    final float away = half + Hud.labelGap() - Hud.labelPadY();
    final boolean below = usual[1] > at[1];
    final List<Spot> spots = new ArrayList<>();
    spots.add(new Spot(below ? Place.BELOW : Place.ABOVE, usual));
    if (below) { // else below is off screen
      addIfOnScreen(spots, Place.ABOVE, usual[0], at[1] - away - usual[3], size);
    }
    addIfOnScreen(spots, Place.RIGHT, at[0] + away, at[1] - usual[3] / 2f, size);
    addIfOnScreen(spots, Place.LEFT, at[0] - away - usual[2], at[1] - usual[3] / 2f, size);
    return spots;
  }

  private static void addIfOnScreen(List<Spot> spots, Place place, float x, float y, Size size) {
    final float w = spots.getFirst().box()[2];
    final float h = spots.getFirst().box()[3];
    if (x >= 0f && y >= 0f && x + w <= size.width() && y + h <= size.height()) {
      spots.add(new Spot(place, new float[] { x, y, w, h }));
    }
  }

  /** The places for the label of an arrow {@code at} a place from {@link Hud#arrowAt}, the usual one first. */
  private static List<Spot> besideArrow(float[] at, Size size) {
    final float[] box = Hud.labelBacking(0f, 0f, size.textWidth(), size.pips(), size.lineHeight());
    final List<Spot> spots = new ArrayList<>();
    for (int k = 0; k < INWARDS.size(); k++) {
      spots.add(new Spot(INWARDS.get(k), Hud.arrowLabel(at[0], at[1], at[2], at[3], box[2], box[3], k)));
    }
    return spots;
  }

  /** Marks something off screen (or behind) with an arrow at the edge of the screen, pointing its way. */
  void arrow(UiCanvas ui, int width, int height, Vector3f toTarget, Quaternionf view, Tag tag) {
    this.markers.add(new Marker(tag, true, Hud.arrowAt(width, height, toTarget, view), size(ui, width, height, tag)));
  }

  /**
   * Draws the markers added since the last call, at {@code time} (in seconds, for {@link #HOLD}): first all brackets
   * and arrows, then the labels, the most urgent last, so nothing cuts through it.
   */
  void draw(UiCanvas ui, float time) {
    this.markers.sort(URGENCY); // stable: equally urgent ones stay in the order they were added
    for (var marker : this.markers) {
      place(marker, time);
    }
    noteChanges(time);
    for (var marker : this.markers.reversed()) {
      final float[] c = marker.tag.color();
      if (marker.arrow) {
        Hud.arrow(ui, marker.at, c[0], c[1], c[2]);
      } else {
        Hud.brackets(ui, marker.at, c[0], c[1], c[2], marker.tag.alpha());
      }
    }
    for (int i = this.markers.size() - 1; i >= 0; i--) {
      final var tag = this.markers.get(i).tag;
      final float[] box = this.markers.get(i).label.box();
      final float[] c = tag.color();
      final boolean over = this.markers.subList(i + 1, this.markers.size()).stream()
          .anyMatch(m -> overlap(m.label.box(), box, 0f));
      Hud.label(ui, box, tag.text(), tag.pips(), c[0], c[1], c[2], tag.alpha(), over ? OVER_ANOTHER : 1f);
    }
    final var old = this.before;
    this.before = this.markers;
    this.markers = old;
    this.markers.clear();
    this.texts.clear();
  }

  /** Finds the place of a marker's label, the more urgent ones having theirs. */
  private void place(Marker marker, float time) {
    final float space = SPACE * Hud.zoom();
    final var last = last(marker);
    marker.time = time;
    if (last != null) {
      marker.follow(last, time);
    }
    final boolean usualFree = free(marker, marker.usual(), space);
    if (!usualFree) {
      marker.takenAt = time;
    }
    // near the bottom the usual place itself changes: the most urgent label follows it, unless it just moved
    final boolean mostUrgent = marker == this.markers.getFirst();
    final boolean elsewhere = last != null && last.label.place() != marker.usual().place()
        && (last.moved() || !mostUrgent || time - last.changedAt < HOLD);
    final boolean back = !elsewhere || usualFree && mayGoBack(marker, time);
    if (elsewhere) {
      marker.order.sort(Comparator.comparing(s -> s == marker.usual() ? back ? 0 : 2
          : s.place() == last.label.place() ? 1 : 3));
    }
    marker.label = firstFree(marker, last, back);
    if (last != null && marker.label != null && marker.label.place() != last.label.place()
        && tooMany(marker, time)) {
      keep(marker, last.label.place());
    }
    // no free place: others may go elsewhere for it, the less urgent ones rather than the more urgent ones
    for (int i = this.markers.indexOf(marker); marker.label == null && i >= 0; i--) {
      makeRoom(marker, marker.order, this.markers.subList(0, i), MOVES);
    }
    if (marker.label == null) {
      marker.label = marker.usual();
    }
  }

  /** Whether a label that is elsewhere may go back to its usual place, which is free. */
  private boolean mayGoBack(Marker marker, float time) {
    final boolean nothingNear = free(marker, marker.usual(), FAR * Hud.zoom());
    if (nothingNear && this.markers.size() == 1) {
      return true; // it is alone
    }
    final float since = marker.gaveWay ? marker.changedAt : marker.changedBefore;
    return time - since >= HOLD && (nothingNear || time - marker.takenAt >= HOLD)
        && lasts(marker, marker.usual().place()) >= AHEAD;
  }

  /**
   * Whether moving the marker's label now would be, or would soon lead to, a third move within {@link #HOLD} seconds.
   */
  private boolean tooMany(Marker marker, float time) {
    return time - marker.changedBefore < HOLD
        || time - marker.changedAt < HOLD && time + lasts(marker, marker.label.place()) < marker.changedAt + HOLD;
  }

  /** Lets a label stay at {@code place} by moving the more urgent ones there instead, if they have room elsewhere. */
  private void keep(Marker marker, Place place) {
    final var spot = at(marker.spots, place);
    if (spot == null || free(marker, spot, SPACE * Hud.zoom())) {
      return; // it goes of its own accord
    }
    final var label = marker.label;
    final var labels = this.markers.stream().map(m -> m.label).toList();
    marker.label = null;
    if (!makeRoom(marker, List.of(spot), List.of(), MOVES)) {
      marker.label = label;
      return;
    }
    for (int i = 0; i < labels.size(); i++) {
      final var m = this.markers.get(i);
      if (m != marker && m.label != labels.get(i)) {
        m.gaveWay = true;
      }
    }
  }

  /**
   * The first free place in the marker's order (null if there is none). A label that has to leave the place it was at
   * in the frame before goes to the one it can stay at the longest instead, or to its usual place if it may ({@code
   * usual}).
   */
  private Spot firstFree(Marker marker, Marker last, boolean usual) {
    final float space = SPACE * Hud.zoom();
    final var free = marker.order.stream().filter(s -> free(marker, s, space)).toList();
    if (free.isEmpty()) {
      return null;
    }
    final var first = free.getFirst();
    if (last == null || first.place() == last.label.place() || usual && first == marker.usual()) {
      return first;
    }
    return free.stream().max(Comparator.comparing(s -> lasts(marker, s.place()))).orElseThrow();
  }

  /**
   * How many seconds from now (up to {@link #AHEAD}) the marker's label could stay at {@code place}, clear of the more
   * urgent labels and on screen, if everything keeps moving as it does now.
   */
  private float lasts(Marker marker, Place place) {
    final var others = this.markers.subList(0, this.markers.indexOf(marker));
    for (float t = AHEAD_STEP; t < AHEAD; t += AHEAD_STEP) {
      // soon twice the least space, so that it does not count on a gap it would only just fit
      final float space = SPACE * Hud.zoom() * (1f + Math.min(1f, t * 10f));
      final var spot = at(marker.spotsIn(t), place);
      if (spot == null || !clearOfTexts(spot, space)) {
        return t;
      }
      for (var other : others) {
        // it follows its usual place, or stays where it is as long as that is on screen
        final var spots = other.spotsIn(t);
        final var there = other.moved() ? at(spots, other.label.place()) : null;
        if (overlap((there != null ? there : spots.getFirst()).box(), spot.box(), space)) {
          return t;
        }
      }
    }
    return AHEAD;
  }

  private static Spot at(List<Spot> spots, Place place) {
    return spots.stream().filter(s -> s.place() == place).findFirst().orElse(null);
  }

  /** Notes when the labels changed their place, once all have one. */
  private void noteChanges(float time) {
    for (var marker : this.markers) {
      final var last = last(marker);
      if (last != null && last.label.place() != marker.label.place()) {
        marker.changedBefore = marker.changedAt;
        marker.changedAt = time;
      }
    }
  }

  /**
   * Places a label by letting the ones in its way move on to another place, which may take further ones to move (up to
   * {@code moves} one after the other). Labels of the markers {@code first} do not leave their usual place for it.
   * Returns whether that worked; if not, nothing changed.
   */
  private boolean makeRoom(Marker marker, List<Spot> spots, List<Marker> first, int moves) {
    final float space = SPACE * Hud.zoom();
    for (var spot : spots) {
      if (!clearOfTexts(spot, space)) {
        continue;
      }
      final var inTheWay = this.markers.stream().filter(m -> covers(m, marker, spot, space)).toList();
      if (inTheWay.isEmpty()) {
        marker.label = spot;
        return true;
      }
      if (moves == 0 || inTheWay.stream().anyMatch(m -> m.settled || !m.moved() && first.contains(m))) {
        continue;
      }
      final var labels = this.markers.stream().map(m -> m.label).toList();
      marker.label = spot;
      marker.settled = true;
      inTheWay.forEach(m -> m.label = null);
      final boolean room = inTheWay.stream().allMatch(m -> makeRoom(m, m.order, first, moves - 1));
      marker.settled = false;
      if (room) {
        return true;
      }
      for (int i = 0; i < labels.size(); i++) {
        this.markers.get(i).label = labels.get(i);
      }
    }
    return false;
  }

  /** Whether a marker's label would cover no other label placed so far, and nothing it should keep clear of. */
  private boolean free(Marker marker, Spot spot, float space) {
    return clearOfTexts(spot, space) && this.markers.stream().noneMatch(m -> covers(m, marker, spot, space));
  }

  /** Whether the label of {@code other}, if it is placed already, is in the way of {@code marker}'s at {@code spot}. */
  private static boolean covers(Marker other, Marker marker, Spot spot, float space) {
    return other != marker && other.label != null && overlap(other.label.box(), spot.box(), space);
  }

  private boolean clearOfTexts(Spot spot, float space) {
    return this.texts.stream().noneMatch(t -> overlap(t, spot.box(), space));
  }

  /** Whether two parts of the screen overlap, or come closer than {@code space} pixels. */
  private static boolean overlap(float[] a, float[] b, float space) {
    return a[0] < b[0] + b[2] + space && b[0] < a[0] + a[2] + space && a[1] < b[1] + b[3] + space
        && b[1] < a[1] + a[3] + space;
  }

  /**
   * The same marker in the frame before, or null. Something can have several (one for each copy of it beyond the walls,
   * which change places when it or the ship flies through a wall): then the two closest to each other are the same.
   */
  private Marker last(Marker marker) {
    final var last = closest(marker, this.before);
    return last != null && closest(last, this.markers) == marker ? last : null;
  }

  private static Marker closest(Marker to, List<Marker> among) {
    Marker best = null;
    for (var m : among) {
      if (m.tag.source() == to.tag.source() && m.arrow == to.arrow
          && (best == null || m.distanceTo(to) < best.distanceTo(to))) {
        best = m;
      }
    }
    return best;
  }
}
