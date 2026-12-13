"""Tests for the notify step in the SPT deploy and the GTNH release drop.

Why this file exists
--------------------
Both workflows tell the box how the run went with

    ssh <host> bash -s -- "$word" <<'REMOTE'

ssh joins its argv with single spaces, and the remote login shell parses that
line again. So a message passed raw arrived as many words: the helper got the
first one, and anything after a `;` ran as a command on the box. That is the
`see: command not found` with exit 127 seen on 2026-12-12.

The message now travels as two words that cannot be split or expanded - its byte
length, then its base64 - and the box checks the length before it calls the
helper.

These tests run the real block out of each workflow file against a fake ssh that
joins its argv and re-parses the line the way the real one does, so a regression
back to "$msg" fails here instead of on the game box. No network, no PyYAML, no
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

WORKFLOWS = {
    "deploy-spt": os.path.join(REPO, ".github", "workflows", "deploy-spt.yml"),
    "release": os.path.join(REPO, ".github", "workflows", "release.yml"),
}

HELPER = "/usr/local/sbin/jsf-ci-notify.sh"


def notify_script(path):
    """The notify step's whole shell, read straight out of the workflow file.

    The step is a `run: |` block that ends in a REMOTE heredoc. Its body is
    indented by the YAML block scalar, so every line is dedented by the same
    amount before it is run. The whole body is taken - the case that builds the
    message, the key check and the heredoc - because the message is built above
    the ssh line. Anchoring lower down (on msg_len= or on set -u) misses the
    case and leaves msg unset.
    """
    with open(path, encoding="utf-8") as fh:
        lines = fh.read().splitlines()
    try:
        at = next(i for i, line in enumerate(lines) if "name: Notify" in line)
    except StopIteration:  # pragma: no cover - fails the suite by design
        raise AssertionError(f"no Notify step in {path}")
    run_at = next(i for i in range(at, len(lines)) if lines[i].strip() == "run: |")
    key_indent = len(lines[run_at]) - len(lines[run_at].lstrip())
    body = []
    for line in lines[run_at + 1:]:
        if line.strip() and (len(line) - len(line.lstrip())) <= key_indent:
            break
        body.append(line.strip())
    while body and not body[-1]:
        body.pop()
    return "\n".join(body) + "\n"


def remote_script(path):
    """Just the heredoc body: the part that runs on the box."""
    script = notify_script(path).splitlines()
    at = next(i for i, line in enumerate(script) if line.startswith("ssh "))
    return "\n".join(script[at + 1:-1]) + "\n"


def step_header(path):
    """The lines from the step name to `run: |`: the keys that decide it runs."""
    with open(path, encoding="utf-8") as fh:
        lines = fh.read().splitlines()
    at = next(i for i, line in enumerate(lines) if "name: Notify" in line)
    run_at = next(i for i in range(at, len(lines)) if lines[i].strip() == "run: |")
    return "\n".join(lines[at:run_at]) + "\n"


def command_lines(path):
    """The remote body without comments or blank lines, for a drift check."""
    return [
        line
        for line in remote_script(path).splitlines()
        if line.strip() and not line.strip().startswith("#")
    ]


JOB_OF = {"deploy-spt": "deploy", "release": "deploy-prod-drop"}


def job_block(path, job):
    """One job's YAML text: its key to the next top-level job key.

    Used to prove that a variable the notify step reads is set somewhere in
    scope - on the step or on the job - instead of only in the test's own env.
    """
    with open(path, encoding="utf-8") as fh:
        lines = fh.read().splitlines()
    start = next(i for i, line in enumerate(lines) if line.rstrip() == "  " + job + ":")
    for i in range(start + 1, len(lines)):
        if lines[i].strip() and not lines[i].startswith("    "):
            return "\n".join(lines[start:i]) + "\n"
    return "\n".join(lines[start:]) + "\n"


def expected_message(workflow, text):
    """The sentence the step builds for a failed run, with text in it."""
    if workflow == "deploy-spt":
        return f"patchee {text} deploy to PatcheeTest01 FAILED; see the run log"
    return f"patchee {text} GTNH drop FAILED; no restart"


class NotifyQuotingTest(unittest.TestCase):
    maxDiff = None

    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="notify-")
        self.addCleanup(shutil.rmtree, self.tmp, ignore_errors=True)
        self.bindir = os.path.join(self.tmp, "bin")
        os.makedirs(self.bindir)
        self.home = os.path.join(self.tmp, "home")
        os.makedirs(os.path.join(self.home, ".ssh"))
        for key in ("spt_deploy", "gtnh_drop"):
            open(os.path.join(self.home, ".ssh", key), "w").close()
        self.delivered_path = os.path.join(self.tmp, "delivered")
        self.recorder = os.path.join(self.tmp, "record.sh")
        with open(self.recorder, "w", encoding="utf-8") as fh:
            fh.write('#!/bin/sh\nprintf "%s" "$1" > "$NOTIFY_OUT"\n')
        os.chmod(self.recorder, 0o755)
        ssh = os.path.join(self.bindir, "ssh")
        with open(ssh, "w", encoding="utf-8") as fh:
            # The real contract: drop the host, join the rest with single spaces, and
            # give that line to a shell that reads the body from stdin.
            fh.write(
                "#!/bin/bash\n"
                "host=$1; shift\n"
                # NOTIFY_SSH_EXIT simulates a transport failure; real ssh exits 255.
                'if [ -n "${NOTIFY_SSH_EXIT:-}" ]; then exit "$NOTIFY_SSH_EXIT"; fi\n'
                'body=$(cat | sed "s|' + HELPER + '|$RECORDER|g")\n'
                'printf "%s" "$body" | bash -c "$*"\n'
            )
        os.chmod(ssh, 0o755)

    def env(self, **extra):
        env = {
            "PATH": self.bindir + os.pathsep + os.environ["PATH"],
            "HOME": self.home,
            "INSTANCE": "PatcheeTest01",
            "OUTCOME": "failed",
            "TAG": "v1.0.0",
            "GTNH_INSTANCE": "GTNH",
            "RECORDER": self.recorder,
            "NOTIFY_OUT": self.delivered_path,
        }
        env.update(extra)
        return env

    def run_step(self, workflow, **extra_env):
        script = notify_script(WORKFLOWS[workflow]).replace(
            "${{ job.status }}", "failure"
        )
        proc = subprocess.run(
            ["bash", "-e", "-c", script],
            env=self.env(**extra_env),
            capture_output=True,
            text=True,
        )
        return proc.returncode, proc.stdout + proc.stderr

    def delivered(self):
        if not os.path.exists(self.delivered_path):
            return None
        with open(self.delivered_path, encoding="utf-8") as fh:
            return fh.read()

    def reset(self):
        if os.path.exists(self.delivered_path):
            os.remove(self.delivered_path)

    def test_the_whole_message_reaches_the_helper(self):
        hostile = "a b;c $HOME `id` 'q' \"d\" -n 100% \u2713"
        for workflow in WORKFLOWS:
            with self.subTest(workflow=workflow):
                self.reset()
                rc, log = self.run_step(workflow, JAR=hostile, TAG=hostile)
                self.assertEqual(rc, 0, log)
                self.assertEqual(
                    self.delivered(), expected_message(workflow, hostile), log
                )

    def test_a_damaged_payload_is_refused(self):
        cases = {
            "invalid base64": ["7", "!!!!"],
            "length disagrees": ["80", "cGF0Y2hlZQ=="],
            "length not a number": ["x7y", "cGF0Y2hlZQ=="],
            "no length": ["", "cGF0Y2hlZQ=="],
            "no words": [],
        }
        for workflow in WORKFLOWS:
            body = remote_script(WORKFLOWS[workflow])
            for label, args in cases.items():
                with self.subTest(workflow=workflow, case=label):
                    self.reset()
                    proc = subprocess.run(
                        ["bash", "-s", "--"] + args,
                        input=body,
                        capture_output=True,
                        text=True,
                        env=self.env(),
                    )
                    self.assertNotEqual(proc.returncode, 0, proc.stdout + proc.stderr)
                    self.assertFalse(os.path.exists(self.delivered_path), proc.stdout)

    def test_an_empty_encode_is_reported_and_does_not_fail_the_run(self):
        stub = os.path.join(self.bindir, "base64")
        with open(stub, "w", encoding="utf-8") as fh:
            fh.write("#!/bin/sh\nexit 0\n")
        os.chmod(stub, 0o755)
        for workflow in WORKFLOWS:
            with self.subTest(workflow=workflow):
                self.reset()
                rc, log = self.run_step(workflow, JAR="x.jar")
                self.assertEqual(rc, 0, log)
                self.assertIn("encoded to nothing", log)
                self.assertFalse(os.path.exists(self.delivered_path), log)

    def test_a_missing_helper_is_a_quiet_no_op(self):
        missing = os.path.join(self.tmp, "no-helper-here.sh")
        rc, log = self.run_step("deploy-spt", JAR="x.jar", RECORDER=missing)
        self.assertEqual(rc, 0, log)
        self.assertIn("is not installed on this box yet", log)

    def test_a_transport_failure_does_not_change_the_run(self):
        for workflow in WORKFLOWS:
            with self.subTest(workflow=workflow):
                rc, log = self.run_step(workflow, JAR="x.jar", NOTIFY_SSH_EXIT="255")
                self.assertEqual(rc, 0, log)

    def test_a_failing_helper_is_only_logged(self):
        failing = os.path.join(self.tmp, "fail.sh")
        with open(failing, "w", encoding="utf-8") as fh:
            fh.write("#!/bin/sh\nexit 1\n")
        os.chmod(failing, 0o755)
        for workflow in WORKFLOWS:
            with self.subTest(workflow=workflow):
                rc, log = self.run_step(workflow, JAR="x.jar", RECORDER=failing)
                self.assertEqual(rc, 0, log)

    def test_the_step_still_runs_after_a_failure(self):
        """Without if: always() the step never runs in the one case it exists for."""
        for workflow, keys in (
            ("deploy-spt", ("OUTCOME", "JAR")),
            ("release", ("TAG", "GTNH_INSTANCE")),
        ):
            with self.subTest(workflow=workflow):
                path = WORKFLOWS[workflow]
                header = step_header(path)
                self.assertIn("if: always()", header)
                block = job_block(path, JOB_OF[workflow])
                for key in keys:
                    self.assertIn(key + ":", block)

    def test_the_two_remote_blocks_do_not_drift(self):
        """The release block is a copy of the deploy one; only comments may differ."""
        self.assertEqual(
            command_lines(WORKFLOWS["deploy-spt"]),
            command_lines(WORKFLOWS["release"]),
        )

    def test_the_old_unquoted_shape_is_caught(self):
        script = notify_script(WORKFLOWS["deploy-spt"])
        new_line = (
            'ssh spt-deploy bash -s -- "$msg_len" "$msg_b64" <<\'REMOTE\' || true'
        )
        self.assertIn(new_line, script)
        old = script.replace(new_line, 'ssh spt-deploy bash -s -- "$msg" <<\'REMOTE\'')
        proc = subprocess.run(
            ["bash", "-e", "-c", old],
            env=self.env(JAR="x.jar"),
            capture_output=True,
            text=True,
        )
        self.assertNotEqual(proc.returncode, 0, proc.stdout)
        self.assertIn("command not found", proc.stdout + proc.stderr)


if __name__ == "__main__":
    unittest.main()
