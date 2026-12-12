# Contributing

## Where your work goes

All work lands on `staging` first. `staging` is the default branch.

Open every feature pull request against `staging`. Review happens on the pull
request there.

CI and review run on a pull request. In this repository the CI workflows trigger
on pull requests into `main`, not on pull requests into `staging`, so a
`staging` pull request gets human review only. Run the project's tests on your
machine before you ask for review.

## How work reaches production

`main` holds the production state. Do not push to it directly.

`main` changes only through a promote pull request that goes from `staging` to
`main`. The **Promote Gate** workflow (`.github/workflows/promote-gate.yml`)
runs on every pull request that targets `main`:

- a pull request from `staging` passes;
- a pull request from a Dependabot branch (`dependabot/...`) also passes;
- a pull request from any other branch fails.

Dependabot opens its pull requests against the default branch, `staging`, so the
Dependabot exception above only matters if someone retargets one of its pull
requests to `main`.

Branch protection is applied to `staging` and `main` as one step of the
staging-to-production rollout. Once that step is in place, a direct push is
rejected and deleting the branch is blocked. Until then this document is the
rule, not a server-side block.

## Releases

When we ship, the release is tagged from `main`, after a promote pull request
has merged.

## The short version

1. Branch off `staging`.
2. Open a pull request into `staging`.
3. Get human review, and run the tests locally, because CI does not run on
   `staging` pull requests.
4. A maintainer promotes `staging` to `main` with a promote pull request.
5. When we ship, tag the release from `main`.

Older notes in this repository may still say to branch off `main`. `staging` is
the current rule.
