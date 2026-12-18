# CI and workflows

For a maintainer who needs to know what runs on a push, a PR, a tag or a schedule, and which log lines a failure
means. The release process is [RELEASING.md](RELEASING.md); the tests are [../dev/TESTING.md](../dev/TESTING.md).

## The six workflows

| File | Trigger | Purpose |
|---|---|---|
| `ci.yml` | PR to `main`, push to `main`, manual dispatch | Build, smoke test, release-engine tests, jar attestation. |
| `deploy-spt.yml` | Push to `main`, manual dispatch | Build, drop the jar on the SPT test instance, restart it only when empty, smoke it, roll back on failure. |
| `release.yml` | Manual dispatch, tag `v*` | Prepare notes, build the tag, attest the jar, open a draft release, then drop the jar on GTNH behind the `production-drop` environment. |
| `lint.yml` | PR to `main`, push to `main`, manual dispatch | actionlint syntax and shell checks plus zizmor security checks over the workflow files. |
| `security.yml` | Push/PR to `main`, weekly cron (`0 6 * * 1`) | Submit the Gradle dependency graph for Dependabot alerts. |
| `dependabot-automerge.yml` | PR event | Enable squash auto-merge for a genuine Dependabot PR. |

The contributor-facing view of the same flow is [CONTRIBUTING.md](../../CONTRIBUTING.md).

## `ci.yml`

| Job | What it does |
|---|---|
| `Build & Format` | Validates the wrapper, sets up JDK 17 and JDK 25, runs `./gradlew build --no-daemon`, uploads `build/libs/*.jar` excluding `-dev` and `-sources`. |
| `Server smoke test (self-test must pass)` | Builds a throwaway server in `run/server`, writes `config/patchee.cfg` with `runSelfTest=true`, boots `./gradlew runServer` under a 900-second timeout, waits for `[SelfTest] result:`, then greps the expected lines and `0 failed`. |
| `Release Engine Tests` | `python3 -m unittest -v` over `test_release`, `test_notify_quoting` and `test_spt_probe` in `.github/scripts`. |
| `Attest release jar` | `actions/attest` over the jar artifact this run uploaded, signed through the job's own `id-token`. Skipped on a pull request opened from a fork, which has a read-only token. |


The smoke job asserts these lines:

- `[DollyFix] Dolly now accepts`
- `[MattockFix] mattock shovel materials`
- `[VeinConfig] wrote config/veinminer/`
- `[VeinConfig] verified:`
- `[AuroraBreak] armed`
- `[ArcticFurBreak] armed`
- `[TeamChunkCap] armed`
- `[PickRank] ARMED`
- `[FinalCastleBreak] armed`
- `[GlassBreak] Blood Arsenal is not installed - skipped`

`[EndFightReset] ARMED` is not asserted; the dev runtime has HEE, and the new SelfTest check runs only when HEE is present, so CI also sees no HEE code path.

PickRank arms on the dev runtime because ServerUtilities 2.4.9 is a test-runtime dependency; a pack without ServerUtilities gets the clean skip line instead.

Blood Arsenal is not on the dev runtime, so CI sees the GlassBreak skip line. The `[GlassBreak] armed ...` line only
appears on a server that has it. The FinalCastle line is asserted in its armed form only; read the workflow before
changing a target. The same job also asserts `[SelfTest] result: <n> passed, 0 failed`, so a feature that arms but
fails its check still fails the job.

`PollutionVisuals` is not in the grep list. CI runs a dedicated server, and the feature checks the side before it
looks for GregTech, so CI sees
`[PollutionVisuals] dedicated server - no client renderer, skipped`. Its client decision is proven by
`PollutionVisualsTest`.

A failure in the smoke job is usually one of:

1. the server did not reach the first tick (a mod crash, a missing dependency);
2. a feature armed differently because a dev-runtime pin changed;
3. a log line was edited without updating the workflow.

## `release.yml`

Four jobs: `prepare`, `build-release`, `publish`, `deploy-prod-drop`. The full behaviour, inputs and draft rule are
in [RELEASING.md](RELEASING.md). The one thing to remember here: `publish` uses `--draft`, so a green run does not
publish anything. After the draft release is created, `publish` also attests the released jar with
`actions/attest`.

`deploy-prod-drop` copies the tagged jar into GTNH's `mods/` folder. The copy is written to `.ci-staging/` next to
`mods/`, never inside it, because 1.7.10 loads any jar it finds in `mods/` and two jars with the same mod id stop
the server from starting. Its sha256 is compared with the release asset there, then the older live jar is renamed to
`.bak-<UTC stamp>` and the checked file is moved into `mods/` in one rename; any other live `patchee-*.jar` is
archived too. It does not restart GTNH and it does
not touch a player; the owner's AMP schedule owns the restart, and the new jar loads at the next boot. The job runs
under the `production-drop` environment and needs `contents: write` only because the release it downloads is still a
draft; the environment gate, not the token, is what guards it. Add required reviewers for that environment in
Settings -> Environments and the job waits for one of them before it copies anything. On a public repository
environments are free. Until reviewers are added, the job runs unattended.

It needs the deploy key `SPT_SSH_KEY`, or `GTNH_SSH_KEY` if that is set instead, and the variables `GTNH_INSTANCE`,
`GTNH_HOST` and `GTNH_PORT` override their defaults (`GTNH`, `46.4.120.77`, `2222`).

## `deploy-spt.yml`

Runs on every push to `main`, that is every merged pull request, and by hand from the Actions tab. It builds the
jar, copies it into the test instance's `Minecraft/mods/`, renames every older live jar to `.bak-<UTC stamp>`,
and then:

1. counts the players. The helper `/home/amp/findplayer.sh` is used when it exists; otherwise it counts
   `logged in with entity id` against `lost connection: ` in `logs/latest.log`, after the last
   `Starting minecraft server` line, because that is the file and the boot where 1.7.10 writes them. The mod
   loader lines it probes for live in `logs/fml-server-latest.log` instead. A stopped instance counts as zero;
   a table or log it cannot read counts as unknown. The count is read again immediately before the restart.
2. with zero players it turns `B:runSelfTest=true` on for the coming boot, moves the per-boot loader log aside,
   restarts the instance with `ampinstmgr -r`, and waits up to 300 seconds for the recreated log to name the jar
   and print `[SelfTest] result: ... 0 failed`. Because the log is recreated, a line from an earlier boot cannot
   pass the check. The config flag is put back afterwards. When the flag cannot be turned on at all, the run fails
   and rolls back instead of passing on a copy, so a green run from that step means the patches ran. A run that
   reported `deferred` means only that the jar was dropped and nothing was tested.
3. on a failed probe it renames the new jar to `.failed-<UTC stamp>`, puts the previous jar back, restarts and
   waits for that jar to load. If someone joined while the failed jar was live, it stops before the restart
   instead and leaves the rollback to a person.
4. with one or more players, or a count it cannot prove, it leaves the jar in place and exits green with a note:
   the restart is the owner's decision.

Two honest limits: the count is `unknown` whenever `latest.log` no longer holds the `Starting minecraft server`
line for this boot, which happens once the log rotates, and a stopped instance is treated as empty and is started
by the restart. `mods/` keeps every `.bak-<stamp>` and `.failed-<stamp>`, and `logs/` keeps every
`fml-server-latest.log.prev-<stamp>-<label>`, and both are pruned by hand.

The script that does the work on the box is `.github/scripts/spt-deploy.sh`; the log of every run is uploaded as
the `spt-deploy-log` artifact. The instance is the variable `SPT_INSTANCE`, default `PatcheeTest01`, which is the
Forge test instance. The AMP instance named `SPT` is a Tarkov server and has no Minecraft folder.

## `lint.yml`

Two jobs. `actionlint` downloads actionlint 1.7.12 and verifies its sha256 before running it over the workflow
files. `zizmor` runs zizmor 1.33.1 through the pinned `zizmor-action` with online audits off (offline audits
only). Both jobs are required checks on `main` once the manual post-merge branch-protection step is applied.

## `security.yml`

Submits the Gradle dependency graph with `gradle/actions/dependency-submission` so Dependabot alerts have data. It
is skipped on pull requests. CodeQL is not configured in this workflow: it runs through GitHub's default CodeQL
setup on this public repository, which produces the `Analyze (java-kotlin)` and `Analyze (actions)` checks that
branch protection requires.

## Dependabot

`.github/dependabot.yml` enables the `github-actions` ecosystem only, weekly, grouped, at most 5 open PRs. The
Gradle ecosystem is intentionally off: Dependabot cannot resolve the GTNH / RetroFuturaGradle toolchain and would
only produce failing runs.

`dependabot-automerge.yml` runs on `pull_request`, not `pull_request_target`, and never checks out or runs code
from the pull request. It enables squash auto-merge only when the pull request author is Dependabot, the head
repository is this repository and the branch starts with `dependabot/`. It does not bypass CI; auto-merge waits
for the required checks.

Branch protection on `main` is applied as a manual post-merge step and requires these pull-request checks:
`Build & Format`, `Server smoke test (self-test must pass)`, `Release Engine Tests`, `Attest release jar`,
`actionlint`, `zizmor`, `Analyze (java-kotlin)` and `Analyze (actions)`. Push-only jobs are not required.

All actions are pinned to full commit SHAs, and Dependabot keeps them fresh. Dependabot updates have a 7-day
cooldown.

## When a job fails

| Symptom | Likely cause |
|---|---|
| `Build & Format` fails at Spotless | Run `./gradlew spotlessApply` and commit. |
| `Build & Format` fails at Checkstyle | A wildcard import. |
| `Build & Format` fails to resolve a dependency | The GTNH maven is down or a pin moved. |
| Smoke job times out | The server never reached the first tick; download the `patchee-smoke-server-log` artifact and read `server.log`. |
| Smoke job misses an arm line | A feature skipped because a mod is absent or a shape changed. |
| Smoke job sees `[SelfTest] FAIL` | A real behavioural regression; the line names the check. |
| `Release Engine Tests` fails | A change to `release.py` without its test, or a changed section order. |

## See also

- [RELEASING.md](RELEASING.md) — tags and drafts.
- [../dev/TESTING.md](../dev/TESTING.md) — the four layers.
- [../internals/SELFTEST.md](../internals/SELFTEST.md) — what the checks do.
