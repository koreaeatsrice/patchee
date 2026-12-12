# Contributing

## Where your work goes

All work lands on `staging` first. `staging` is the default branch.

Open every feature pull request against `staging`. Checks and review run there.

## How work reaches production

`main` holds the production state. Nobody pushes to it.

`main` only changes through a promote pull request that goes from `staging` to
`main`. The **Promote Gate** workflow checks that promote pull request. It fails
when the pull request comes from any branch other than `staging`.

## Releases

Releases are tagged from `main`, after a promote pull request has merged.

## The short version

1. Branch off `staging`.
2. Open a pull request into `staging`.
3. Wait for checks and review. Fix anything that fails.
4. A maintainer promotes `staging` to `main` with a promote pull request.
5. Release from `main` when you need to ship.
