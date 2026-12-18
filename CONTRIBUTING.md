# Contributing

The rules for a change are in [AGENTS.md](AGENTS.md). The step-by-step for a feature is
[docs/dev/WORKFLOW.md](docs/dev/WORKFLOW.md). This page is only the pipeline: what runs,
when it runs, and which part of it can only run after a merge.

## The flow

```
topic branch -> pull request into main -> review -> squash-merge -> push to main
                                                                   |-> ci.yml (build, smoke, tests, attest)
                                                                   |-> deploy-spt.yml (staging drop + smoke)
release dispatch -> release.yml (notes, tag, jar, attest, draft release, GTNH drop behind approval)
```

1. Branch from `main`, one topic per branch. Commit subjects are Conventional Commits;
   the release engine parses them.
2. Open the pull request against `main` with the usual three sections and the
   AI-GENERATED banner. `ci.yml` runs on it: Build & Format, the server smoke test, the
   release-engine tests, and a jar attestation. `lint.yml` runs actionlint and zizmor on
   the same pull request. All of them must pass; the attestation job is skipped on a pull
   request opened from a fork, which gets a read-only token.
3. Two independent reviewers, then a squash-merge pinned to the reviewed head. `main`
   is the only long-lived branch; there is no staging branch.
4. The merge is a push to `main`, so `ci.yml` runs again on it and `deploy-spt.yml`
   starts: it builds the jar, copies it into the test server's `mods/` folder, and - only
   when no player is connected - restarts that one server and waits for the mod's own
   `[SelfTest] result: ... 0 failed` line. A failed self-test puts the previous jar back
   and restarts again. When a player is connected the jar is left in place and the run
   still goes green, so a green run there means "dropped", not "tested": nothing turns the
   self-test on in that case, and the new jar loads unverified at the next boot. When the
   self-test cannot be turned on at all on a run that does restart, the run fails.
5. Releases are a manual dispatch of `release.yml`. It bumps, tags, builds, attests the
   released jar, opens a draft GitHub release, and then the `deploy-prod-drop` job copies
   the tagged jar into GTNH's `mods/` folder. That job sits behind the `production-drop`
   environment, and it never restarts GTNH.

## What only works after the merge

Be clear about this when you review a pipeline change. Three legs cannot run on a pull
request, because they trigger on something a pull request is not:

| Leg | Trigger | Why it cannot run before the merge | Manual path |
|---|---|---|---|
| `deploy-spt.yml` | push to `main` | A pull request is not a push to `main`; the workflow file only exists on `main` after the merge. | Actions -> Deploy SPT (staging) -> Run workflow, on any branch. The entry appears in the Actions tab only once the file is on `main`, so the first merge runs unattended. |
| `release.yml` | manual dispatch, tag `v*` | It tags and publishes; running it from a branch would release unreviewed code. | Actions -> Release -> Run workflow with `dry_run` first. |
| `deploy-prod-drop` job | part of `release.yml` | It drops a jar on the live GTNH server, so it needs a real release and the environment approval. | Same dispatch, after the draft release exists. |

The pull request that adds or changes these files is honest about it: the PR body lists
the legs it could not exercise and the manual dispatch that will.

## Secrets and settings

- `SPT_SSH_KEY` - the deploy key for the game box, used by `deploy-spt.yml` and by the
  GTNH drop. `GTNH_SSH_KEY`, if set, takes precedence for the GTNH drop.
- `production-drop` - the GitHub environment in front of the GTNH drop. Add required
  reviewers in Settings -> Environments. Until they are added the job runs unattended.
- Repository variables, all optional: `SPT_INSTANCE` (default `PatcheeTest01`),
  `SPT_HOST`, `SPT_PORT`, `GTNH_INSTANCE` (default `GTNH`), `GTNH_HOST`, `GTNH_PORT`.
- Host keys are pinned in `.github/ssh-known-hosts`. A new host needs its keys there.

## Never

- Never restart GTNH from a workflow. The owner's AMP schedule owns that restart.
- Never leave two live `patchee-*.jar` files in a `mods/` folder. The older one is
  renamed to `.bak-<UTC stamp>`, which the loader stops scanning.
- Never put a key, a password or a token in a workflow file. Secrets only.

The workflow reference, job by job, is [docs/ops/CI.md](docs/ops/CI.md).
