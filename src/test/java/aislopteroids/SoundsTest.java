package aislopteroids;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import engine.audio.AudioData;

class SoundsTest {
  /** The loops must join without a click: the step from the last sample to the first is like any other step. */
  @Test
  void theAmbienceLoopsJoinWithoutAClick() {
    final Map<String, AudioData> loops = Map.of("title", Sounds.titleAmbience(), "play", Sounds.playAmbience(), "hum",
        Sounds.engineHum(), "danger", Sounds.danger());
    loops.forEach((name, data) -> {
      final int ch = data.channels();
      final short[] s = data.samples();
      final int frames = data.frames();
      for (int c = 0; c < ch; c++) {
        int largestStep = 1;
        int peak = 0;
        for (int i = 0; i + 1 < frames; i++) {
          largestStep = Math.max(largestStep, Math.abs(s[(i + 1) * ch + c] - s[i * ch + c]));
          peak = Math.max(peak, Math.abs(s[i * ch + c]));
        }
        final int wrap = Math.abs(s[c] - s[(frames - 1) * ch + c]);
        assertTrue(wrap <= largestStep, name + " channel " + c + ": a jump of " + wrap + " where it loops (largest "
            + "step inside: " + largestStep + ")");
        assertTrue(peak > Short.MAX_VALUE * 0.2 && peak < Short.MAX_VALUE * 0.6, name + ": peak " + peak);
      }
    });
  }

  /** The warning beep is short, clearly heard, and starts and ends at silence (no click). */
  @Test
  void theWarningBeepIsShortAndClickFree() {
    final var data = Sounds.warning();
    final short[] s = data.samples();
    assertTrue(data.frames() < data.sampleRate() * 0.25f, "frames: " + data.frames());
    int peak = 0;
    for (short v : s) {
      peak = Math.max(peak, Math.abs(v));
    }
    assertTrue(peak > Short.MAX_VALUE * 0.15, "peak " + peak);
    assertTrue(Math.abs(s[0]) < peak * 0.05 && Math.abs(s[s.length - 1]) < peak * 0.05, "silent at both ends");
  }

  /** The shield-down tone is short, soft, and starts and ends at silence. */
  @Test
  void theShieldDownToneIsShortSoftAndClickFree() {
    final var data = Sounds.shieldDown();
    final short[] s = data.samples();
    assertTrue(data.frames() < data.sampleRate() * 0.6f, "frames: " + data.frames());
    int peak = 0;
    for (short v : s) {
      peak = Math.max(peak, Math.abs(v));
    }
    assertTrue(peak > Short.MAX_VALUE * 0.1 && peak < Short.MAX_VALUE * 0.5, "soft: peak " + peak);
    assertTrue(Math.abs(s[0]) < peak * 0.05 && Math.abs(s[s.length - 1]) < peak * 0.05, "silent at both ends");
  }
}
