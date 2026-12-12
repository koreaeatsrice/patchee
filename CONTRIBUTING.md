# Contributing

## Where your work goes

All work lands on `staging` first. `staging` is the default branch.

Open every feature pull request against `staging`. Review happens on the pull
request there.

CI and review run on the pull request into `staging`. Only the code-scanning
checks trigger there; the build, smoke test and release-engine jobs trigger on
pull requests into `main`. Run the tests on your machine before you ask for
review.

## How work reaches production

`main` holds the reviewed state a release is cut from.

`main` changes only through a promote pull request that goes from `staging` to
`main`. The **Promote Gate** workflow (`.github/workflows/promote-gate.yml`) is
configured to run on every pull request that targets `main`:

- a pull request from `staging` passes;
- a pull request from a Dependabot branch (`dependabot/...`) also passes;
- a pull request from any other branch fails.

Dependabot opens its pull requests against the default branch, `staging`, so the
Dependabot exception above only matters if someone retargets one of its pull
requests to `main`.

Branch protection will be applied to `staging` and `main` as one step of the
staging-to-production rollout. Once that step is in place, a direct push is
rejected and deleting the branch is blocked. Until then this document is the
rule, not a server-side block, and a direct push to `main` is still possible;
do not make one.

## Releases

When we ship, the release will be tagged from `main`, after a promote pull
request has merged.

## The short version

1. Branch off `staging`.
2. Open a pull request into `staging`.
3. Get review, and run the tests locally, because the build and test jobs do not
   run on `staging` pull requests.
4. A maintainer promotes `staging` to `main` with a promote pull request.
5. When we ship, the release will be tagged from `main`.
