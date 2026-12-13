"""Tests for the mod-loader line the SPT deploy probe waits for.

Why this file exists
--------------------
`probe()` in `.github/scripts/spt-deploy.sh` decides that the new jar loaded by
grepping `logs/fml-server-latest.log`. The string it greps for drifted once
already: it looked for `Examining <jar> to load`, which Forge 1.7.10 never
writes, so a good boot looked like a bad one. It also carried a second,
unbounded alternative (`Examining for coremod candidacy <jar>`) that can match
names the script itself creates for backups and failed jars.

Only one line is real. For every jar in `mods/`, FML 7.99.40.1614 writes, at
DEBUG level:

    [02:04:54] [Server thread/DEBUG] [FML/]: Examining file patchee-7c59f9a.jar for potential mods

and it never writes `Examining <jar> to load`. The text after the jar name
(` for potential mods`) right-anchors the match, so a backup renamed to
`<jar>.bak-<stamp>` or `<jar>.failed-<stamp>` cannot satisfy it.

These tests pin the string in the script and then run the real match rule -
`grep -qF` with the same pattern - against fixture logs, so a drift back to the
ghost line fails here instead of on the game box. No network, no PyYAML, no
game box needed.
"""

from __future__ import annotations

import os
import shutil
import subprocess
import tempfile
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))
SCRIPT = os.path.join(REPO, ".github", "scripts", "spt-deploy.sh")

JAR = "patchee-3a98bb7.jar"

# The one literal the script must carry. `$jar` is the shell variable in probe();
# the tests substitute a real name into it, just as the script does at run time.
PATTERN = "Examining file $jar for potential mods"


def read_script():
    with open(SCRIPT, encoding="utf-8") as fh:
        return fh.read()


def matches(jar, log):
    """Run the script's match rule for one jar against one log file.

    This is `grep -qF "<pattern>" "$LOG"` with the shell variable filled in:
    fixed-string matching, so no character in a jar name is a regex.
    """
    pattern = PATTERN.replace("$jar", jar)
    proc = subprocess.run(
        ["grep", "-qF", pattern, log],
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
    )
    return proc.returncode == 0


class SptProbeTest(unittest.TestCase):
    maxDiff = None

    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="spt-probe-")
        self.addCleanup(shutil.rmtree, self.tmp, ignore_errors=True)

    def log_with(self, *lines):
        """A fixture log holding these lines, in one temp file."""
        path = os.path.join(self.tmp, "fml-server-latest.log")
        with open(path, "w", encoding="utf-8") as fh:
            fh.write("\n".join(lines) + "\n")
        return path

    def test_the_script_carries_the_one_real_line(self):
        self.assertIn(PATTERN, read_script())

    def test_the_probe_greps_that_line_and_nothing_else(self):
        """The exact elif, so a second alternative cannot creep back in."""
        line = (
            'elif grep -qF "Examining file $jar for potential mods" '
            '"$LOG" 2>/dev/null; then'
        )
        self.assertIn(line, read_script())

    def test_the_ghost_line_is_gone(self):
        script = read_script()
        self.assertNotIn("to load", script)
        self.assertNotIn("coremod candidacy", script)

    def test_the_real_forge_line_matches(self):
        log = self.log_with(
            "[02:04:54] [Server thread/INFO] [FML/]: Forge Mod Loader version 7.99.40.1614",
            "[02:04:54] [Server thread/DEBUG] [FML/]: Examining file "
            + JAR
            + " for potential mods",
            "[02:04:55] [Server thread/INFO] [FML/]: Forge Mod Loader has successfully loaded",
        )
        self.assertTrue(matches(JAR, log))

    def test_the_real_line_matches_among_other_jars(self):
        log = self.log_with(
            "[02:04:54] [Server thread/DEBUG] [FML/]: Examining file "
            "jarjar-0.4.1-beta.jar for potential mods",
            "[02:04:54] [Server thread/DEBUG] [FML/]: Examining file "
            + JAR
            + " for potential mods",
        )
        self.assertTrue(matches(JAR, log))

    def test_a_coremod_candidacy_line_alone_does_not_match(self):
        log = self.log_with(
            "[02:04:54] [Server thread/DEBUG] [FML/]: Examining for coremod "
            "candidacy " + JAR
        )
        self.assertFalse(matches(JAR, log))

    def test_a_backup_or_failed_variant_does_not_match(self):
        """Names the script itself creates must not pass the probe."""
        for suffix in (".bak-20261213T070000Z", ".failed-20261213T070000Z"):
            with self.subTest(suffix=suffix):
                log = self.log_with(
                    "[02:04:54] [Server thread/DEBUG] [FML/]: Examining file "
                    + JAR
                    + suffix
                    + " for potential mods"
                )
                self.assertFalse(matches(JAR, log))

    def test_a_different_jar_does_not_match(self):
        log = self.log_with(
            "[02:04:54] [Server thread/DEBUG] [FML/]: Examining file "
            "patchee-7c59f9a.jar for potential mods"
        )
        self.assertFalse(matches(JAR, log))

    def test_the_ghost_line_does_not_match(self):
        """The shape the script used to look for is not in any Forge log."""
        log = self.log_with(
            "[02:04:54] [Server thread/INFO] [FML/]: Examining " + JAR + " to load"
        )
        self.assertFalse(matches(JAR, log))


if __name__ == "__main__":
    unittest.main()
