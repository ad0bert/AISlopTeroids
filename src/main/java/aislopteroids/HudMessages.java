package aislopteroids;

import java.util.ArrayList;
import java.util.List;

/**
 * The messages in the middle of the HUD. Two kinds, each with its own lines so neither hides the other: why the ship
 * was lost ("SHIP LOST: ...", and the points for ramming an enemy ship), kept until the next ship appears; and the
 * news ("WAVE 3", "EXTRA SHIP!", ...), each for a few seconds, the latest replacing the one before.
 */
final class HudMessages {
  /** A line to draw, top to bottom, with its opacity (news fades out over its last half second). */
  record Line(String text, float alpha) {
  }

  private final List<String> lost = new ArrayList<>();
  private String news = "";
  private float newsUntil;

  /** Shows {@code text} as news for {@code seconds} from {@code now}, in place of the news before. */
  void say(String text, float seconds, float now) {
    this.news = text;
    this.newsUntil = now + seconds;
  }

  /** The ship was lost: {@code lines} (the cause, maybe the points for a ram) stay until {@link #respawned()}. */
  void lost(String... lines) {
    this.lost.clear();
    this.lost.addAll(List.of(lines));
  }

  /** Ends the news now (e.g. when it moves into the lines of a lost ship). */
  void clearNews() {
    this.newsUntil = 0f;
    this.news = "";
  }

  /** The next ship appeared: the cause of the last loss goes away. */
  void respawned() {
    this.lost.clear();
  }

  /** Whether there is news to show at {@code now}. */
  boolean hasNews(float now) {
    return now < this.newsUntil;
  }

  /**
   * What to draw at {@code now}, top to bottom: the lines of the lost ship (only while there is no ship, so never while
   * one flies), then the news, or {@code idle} when there is no news (null for nothing).
   */
  List<Line> lines(float now, boolean shipAlive, String idle) {
    final var out = new ArrayList<Line>();
    if (!shipAlive) {
      for (var text : this.lost) {
        out.add(new Line(text, 1f));
      }
    }
    if (hasNews(now)) {
      out.add(new Line(this.news, Math.min(1f, (this.newsUntil - now) * 2f)));
    } else if (idle != null) {
      out.add(new Line(idle, 1f));
    }
    return out;
  }
}
