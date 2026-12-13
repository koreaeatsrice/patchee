# Server staging and rollback

For the owner or operator installing a Patchee update on a GTNH server. It covers the artifact, the install, the
post-install check and the rollback. The release itself is [RELEASING.md](RELEASING.md); first install is
[../guide/GETTING-STARTED.md](../guide/GETTING-STARTED.md).

## The artifact

Take the plain `patchee-<version>.jar` from the published GitHub release asset. Do not use the `-dev` jar and do
not build on the server. The file name includes the version, and the release page is the only source.

## The live folder

The folder is `/AMP/Minecraft/mods` inside the GTNH server's container, `AMP_GTNH`. The container is rootless and
runs as the `amp` user, so root's podman cannot see it: run from a root login, the first command fails with
`Error: no container with name or ID "AMP_GTNH" found`. Run these steps as the host user `amp` — `su - amp` — and
then open a shell in the container through `podman exec` as `amp`, not as host root. Stay in `mods/`:

```sh
su - amp
podman exec -it -u amp AMP_GTNH bash
cd /AMP/Minecraft/mods
```

It holds four Patchee files, all `amp:amp 644`:

- `patchee-v1.10.1.jar.bak-uriel-20261130`
- `patchee-v1.10.2.jar.bak-uriel-20261130`
- `patchee-v1.10.3.jar`
- `patchee-v1.10.4.jar`

Two live `.jar` files carry the same modid. That is not a clean state, and the install below repairs it.

## Install

1. Download the published `patchee-v1.10.5.jar` from the release asset on the host, then copy it into the container:
   `podman cp patchee-v1.10.5.jar AMP_GTNH:/AMP/Minecraft/mods/`.
2. Compare its sha256 and its byte size with the asset digest and the asset size. Stop if either differs. The release
   page shows both next to the asset — `sha256:6f66251b…` and `273 KB` on the v1.10.4 page — and
   `gh release view v1.10.5 --json assets` prints both.
3. In the container shell, rename **both** live jars in place, deleting nothing:

   ```sh
   cd /AMP/Minecraft/mods
   mv patchee-v1.10.3.jar patchee-v1.10.3.jar.bak-<date>
   mv patchee-v1.10.4.jar patchee-v1.10.4.jar.bak-<date>
   ```

4. Set the owner and the mode on the copied jar. `podman cp` writes it as root, so the owner is set from a root
   exec inside the container; the mode keeps it readable to `amp`:

   ```sh
   podman exec -u root AMP_GTNH chown amp:amp /AMP/Minecraft/mods/patchee-v1.10.5.jar
   chmod 644 patchee-v1.10.5.jar
   ```

5. Check before the boot: `ls -l patchee*.jar` must print exactly one live jar, the new one. The backups do not
   match that glob, so one line is the pass; to see them too, run `ls -l patchee*`.
6. The server may keep running while the file is copied. The new jar loads on the next boot, and when that boot
   happens is the owner's decision, not this step's.
7. After that boot, in `/AMP/Minecraft/logs/fml-server-latest.log`:
   - require `Examining file patchee-v1.10.5.jar for potential mods`;
   - require no line containing `Duplicate mod found`;
   - check the mod list line reports `patchee(Patchee:v1.10.5)`;
   - require the two fixes to have armed, one line each:
     `[FlightGravityCancel] patched micdoodle8.mods.galacticraft.core.util.WorldUtil` and
     `[BootsJumpBoostHoverSuppress] patched thaumcraft.common.lib.events.EventHandlerEntity`. Without them the log
     cannot tell "patched" from `WorldUtil has not loaded yet this boot`, which is what the feature prints when the
     class has not loaded this boot.

`logs/latest.log` is day-rotated and may not carry these lines; `Examining file ... for potential mods` is a
DEBUG line.

### Why exactly one jar

Plain Forge aborts the boot on a duplicate modid: `Loader.identifyDuplicates` throws `DuplicateModsFoundException`.
This pack also loads `jarjar-0.4.1-beta.jar`, whose `ModCandidateV2Sorter.handleDuplicates` resolves the pair
before FML's own duplicate check runs. It keeps the greater version, and on a tie it keeps the FIRST candidate in
its list. Both Patchee jars report `0.0.0`, so the tie decided it. The boot on 30 Nov logged:

```
Duplicate mod found: com.jointspaceforce.patchee.asm.FMLPlugin, disabling 0.0.0 (/AMP/Minecraft/mods/patchee-v1.10.4.jar) in favor of 0.0.0 (/AMP/Minecraft/mods/patchee-v1.10.3.jar)
```

and then `Examining file patchee-v1.10.3.jar for potential mods`. The earlier file name won and the newer jar
was thrown away.

### Why the rename, and not a subfolder

The loader scans `mods/` and `mods/1.7.10/` one level deep, so a `mods/backup/` subfolder would not be scanned.
The `.jar.bak-<date>` rename is the convention here because the name no longer ends in `.jar`.

## After the boot

Read `/AMP/Minecraft/logs/fml-server-latest.log`:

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

- Do not drop a second Patchee jar in `mods/` "just in case". Plain Forge aborts on the duplicate modid; this
  pack's jarjar sorter disables one copy instead, keeps the greater version, and on a tie keeps the earlier file
  name. Both Patchee jars report `0.0.0`, so v1.10.3 beat v1.10.4 and the later name was disabled. Keep one.
- Do not edit a released jar, and do not patch a third-party jar on disk.
- Do not restart the server as part of a docs or feature PR. Staging is a separate operation.
- Do not copy a `-dev` jar to a production server.

## See also

- [RELEASING.md](RELEASING.md) — how the artifact is made.
- [../guide/GETTING-STARTED.md](../guide/GETTING-STARTED.md) — first install.
- [../guide/TROUBLESHOOTING.md](../guide/TROUBLESHOOTING.md) — a boot that fails.
