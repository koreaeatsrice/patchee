# Server staging and rollback

For the owner or operator installing a Patchee update on a GTNH server. It covers the artifact, the install, the
post-install check and the rollback. The release itself is [RELEASING.md](RELEASING.md); first install is
[../guide/GETTING-STARTED.md](../guide/GETTING-STARTED.md).

## The artifact

Take the plain `patchee-<version>.jar` from the published GitHub release. Do not use the `-dev` jar and do not build
on the server. The file name includes the version, and the release page is the only source.

## Install

1. Download the jar.
2. Stop the server. Patchee loads at boot; a reload does not pick up a new jar.
3. Keep the jar being replaced by renaming it in place: `mv mods/patchee-<old>.jar mods/patchee-<old>.jar.bak-<date>`.
   The `.jar.bak-*` suffix is the convention here because FML does not load such a file. A `mods/backup/` folder
   does not work: FML walks the subfolders of `mods/`, so a `.jar` parked there is still examined.
4. Copy the new jar in: `cp patchee-<version>.jar mods/`. The copy runs as root on this box, so give the file the
   owner and mode the folder uses: `chown amp:amp mods/patchee-<version>.jar` and
   `chmod 644 mods/patchee-<version>.jar`.
5. Check before starting: `ls -l mods/patchee*.jar` must print exactly one live `.jar` plus the `.bak-*` files.
6. Start the server.

### Why exactly one jar

Plain FML aborts the boot on a duplicate modid: `Loader.identifyDuplicates` throws `DuplicateModsFoundException`,
and `loadMods` only catches `MalformedURLException`. This pack also loads `jarjar-0.4.1-beta.jar`, whose
`ModCandidateV2Sorter.handleDuplicates` runs first and disables one copy instead of failing. It logs
`Duplicate mod found: <id>, disabling <version> (<file>) in favor of <version> (<file>)` and keeps the greater
version; on a tie the winner is file order. Both Patchee jars report `0.0.0`, so the tie goes to the file names,
which is how a server can keep running an older jar than the one you copied in. `Examining <file> to load` names
the jar that won. Leave one jar.

## After the boot

Read `logs/latest.log`:

- the banner names the version: `[patchee] Patchee <version> — enabled=...`;
- the arm lines for the mods you run;
- `[SelfTest] result: N passed, 0 failed` if you ran the self-test.

For a first install after a pack update, run the self-test once:

1. set `B:runSelfTest=true` in `config/patchee.cfg`;
2. restart;
3. read the result line and any `FAIL`;
4. set it back to `false` and restart, or leave it off until the next check.

A `SKIP` is a missing mod, not a failure. A `FAIL` is a real problem; the line names the check.

## A pack update removes Patchee

A GTNH pack update replaces the `mods` folder, so Patchee disappears. Reinstall the newest jar after every pack
update. `config/patchee.cfg` survives in `config/`, but the pack can replace GregTech's config, so re-check the
pollution lines after an update.

## Rollback

The jar is the only thing that has to change.

1. Stop the server.
2. Rename the new `mods/patchee-<version>.jar` out of the way: `mv mods/patchee-<version>.jar mods/patchee-<version>.jar.bak-<date>`.
3. Rename the previous jar back: `mv mods/patchee-<old>.jar.bak-<date> mods/patchee-<old>.jar`.
4. Start the server. Confirm the banner names the restored version, or that no `[patchee]` banner appears if you
   rolled back to "not installed".

With no backup jar, delete Patchee from `mods/` and restart. The server returns to stock behaviour. No world data is
migrated and no block or item is removed, because Patchee registers none. `config/patchee.cfg` can stay; it is
ignored when the jar is absent.

A rollback does **not** undo:

- `config/GregTech/Pollution.cfg` and `config/GregTech/Client.cfg`, which Patchee rewrote with a timestamped
  `.bak` next to each. Restore the `.bak` and restart if you want the previous values.
- `config/veinminer/`, rewritten by VeinConfig with no `.bak`. VeinMiner will accept its own settings once Patchee
  stops rewriting them.
- `config/patchee.cfg`, which keeps the last values. Harmless.

## What not to do

- Do not drop a second Patchee jar in `mods/` "just in case". Plain FML aborts on the duplicate modid; this pack's
  jarjar sorter disables one copy instead, keeps the greater version, and settles a version tie by file order. Both
  Patchee jars report `0.0.0`, so the loser is whichever name comes first. Keep one.
- Do not edit a released jar, and do not patch a third-party jar on disk.
- Do not restart the server as part of a docs or feature PR. Staging is a separate operation.
- Do not copy a `-dev` jar to a production server.

## See also

- [RELEASING.md](RELEASING.md) — how the artifact is made.
- [../guide/GETTING-STARTED.md](../guide/GETTING-STARTED.md) — first install.
- [../guide/TROUBLESHOOTING.md](../guide/TROUBLESHOOTING.md) — a boot that fails.
