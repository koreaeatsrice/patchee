package com.jointspaceforce.patchee;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * The README's {@code ## Bug fixes} section is where a class-load hotfix with no
 * switch belongs. It must stay separate from {@code ## Features}: a bug fix is
 * not a feature, has no config key and no banner field. This guard reads the
 * README and pins that split.
 */
class ReadmeBugFixesTest {

    @Test
    void theBugFixesSectionNamesTheBogoSorterHotfix() throws IOException {
        List<String> bugFixes = section(readme(), "## Bug fixes");
        assertFalse(bugFixes.isEmpty(), "README.md must carry a non-empty ## Bug fixes section");
        String text = String.join("\n", bugFixes);
        assertTrue(text.contains("BogoSorter"), "the bug-fix section must name BogoSorter:\n" + text);
        assertTrue(text.contains("Vending Machine"), "the bug-fix section must name Vending Machine:\n" + text);
    }

    @Test
    void theFeaturesSectionDoesNotListBogoSorter() throws IOException {
        String text = String.join("\n", section(readme(), "## Features"));
        assertFalse(text.contains("BogoSorter"), "BogoSorter is a bug fix, not a feature:\n" + text);
    }

    private static List<String> readme() throws IOException {
        Path readme = Paths.get("README.md");
        assertTrue(Files.isRegularFile(readme), "README.md must exist at the project root");
        return Files.readAllLines(readme, StandardCharsets.UTF_8);
    }

    /** Every line after {@code heading} until the next level-two heading. */
    private static List<String> section(List<String> lines, String heading) {
        List<String> body = new ArrayList<String>();
        boolean inside = false;
        for (String line : lines) {
            if (line.startsWith("## ")) {
                if (inside) {
                    break;
                }
                inside = line.trim()
                    .equals(heading);
                continue;
            }
            if (inside) {
                body.add(line);
            }
        }
        return body;
    }
}
