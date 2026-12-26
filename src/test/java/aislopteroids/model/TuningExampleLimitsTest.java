package aislopteroids.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The limits in the example file's comments are the ones the game enforces, in the words of its messages. */
class TuningExampleLimitsTest {
  @TempDir
  Path dir;

  @Test
  void theExampleFileNamesTheLimitsThatAreEnforced() throws IOException {
    final var file = this.dir.resolve("tuning.example.properties");
    Tuning.writeExample(file);
    final var lines = Files.readAllLines(file);
    final var limits = Pattern.compile(".*; (whole number, )?at least ([0-9.]+)(, at most ([0-9.]+))?");
    final var step = new BigDecimal("0.001");
    final Set<String> withMaximum = new HashSet<>();
    for (String key : Tuning.keys()) {
      final int line = IntStream.range(0, lines.size()).filter(n -> lines.get(n).startsWith("#" + key + " = "))
          .findFirst().orElseThrow();
      final var comment = lines.get(line - 1);
      final var m = limits.matcher(comment);
      assertTrue(m.matches(), key + ": " + comment);
      assertFalse(comment.contains(" to 1)"), "the range is said once: " + comment);

      final var below = new BigDecimal(m.group(2)).subtract(step).toPlainString();
      assertEquals(List.of(key + " = " + below + ": must be at least " + m.group(2)), refusals(key, below));
      if (m.group(4) != null) {
        withMaximum.add(key);
        final var above = new BigDecimal(m.group(4)).add(step).toPlainString();
        assertEquals(List.of(key + " = " + above + ": must be at most " + m.group(4)), refusals(key, above));
      } else {
        assertFalse(comment.contains("at most"), comment);
        assertEquals(List.of(), refusals(key, "1e30"), "a largest value the comment does not name");
      }
      if (m.group(1) != null) {
        assertEquals(List.of(key + " = 1.5: must be a whole number"), refusals(key, "1.5"));
      } else {
        assertFalse(comment.contains("whole number"), comment);
        assertTrue(refusals(key, "1.5").stream().noneMatch(p -> p.contains("whole number")), key);
      }
    }
    assertEquals(Set.of("rocks.bounce", "scout.chance", "scout.dodgeChance", "enemy.waitCutPerWave"), withMaximum);
    final var text = String.join("\n", lines);
    assertTrue(text.contains("appears; at least 0.1\n#ship.respawnDelay"), text);
    assertTrue(text.contains("is a scout; at least 0, at most 1\n#scout.chance"), text);
    assertTrue(text.contains("; whole number, at least 1\n#ship.lives"), text);
  }

  /** The problems with the value itself, without those of settings that do not fit together. */
  private static List<String> refusals(String key, String value) {
    final var p = new Properties();
    p.setProperty(key, value);
    return Tuning.from(p).problems().stream().filter(problem -> problem.startsWith(key + " = ")).toList();
  }
}
