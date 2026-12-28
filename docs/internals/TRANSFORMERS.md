# Bytecode transformers

For an implementer changing `asm/` or adding a class-load patch. It covers the coremod entry, the ten transformers,
the contract every one follows, and the class-load-order rules that decide what a transformer can know. The runtime
pipeline is [PIPELINE.md](PIPELINE.md); the 1.7.10 name rules are [../ops/GTNH-INTERNALS.md](../ops/GTNH-INTERNALS.md).

## The coremod entry

`asm/FMLPlugin.java` is the `IFMLLoadingPlugin`. It:

- declares `@IFMLLoadingPlugin.MCVersion("1.7.10")` and
  `@IFMLLoadingPlugin.TransformerExclusions({ "com.jointspaceforce.patchee." })` (`FMLPlugin.java:55-56`), so
  Patchee's own classes never pass through its transformers;
- returns ten class names from `getASMTransformerClass()` (`FMLPlugin.java:60-70`);
- returns `null` from `getModContainerClass()`, `getSetupClass()` and `getAccessTransformerClass()`
  (`FMLPlugin.java:74-76`, `79-81`, `105-107`);
- runs `PollutionPreload.run(gameDirectory)` from `injectData` (`FMLPlugin.java:84-102`).

There is no coremod config file. Each transformer rejects every class except its target with a string comparison.
The built jar declares the entry in its manifest as `FMLCorePlugin: com.jointspaceforce.patchee.asm.FMLPlugin`,
written by the GTNH build from `coreModClass` in `gradle.properties`.

## The ten

| Transformer | Target | Patch class | Sites | Change |
|---|---|---|---|---|
| `LightOverlayTransformer` | `codechicken.nei.moboverlay.MobOverlayScan$Column` | `features/LightOverlayPatch` | `SITE_COUNT = 2` (`LightOverlayPatch.java:52`) | Two comparison constants in the one method that carries them, found by bytecode shape (works on NEI 2.8.176-GTNH and 2.8.178-GTNH; another NEI shape is left exactly as it ships). No call injected; stack map frames stay valid. |
| `TeamChunkCapTransformer` | `serverutils.data.ServerUtilitiesTeamData` | `features/TeamChunkCapPatch` | `SITES_PER_METHOD * 2` (`TeamChunkCapPatch.java:107`) | Return sites in `getMaxClaimChunks` and `getMaxChunkloaderChunks`; injects `ALOAD_0 / SWAP / INVOKESTATIC` per site. The JVM has no `min` instruction, so the clamp has to be a call; this patch injects one at each return site, where the handshake patch injects one at a method entry. |
| `FinalCastleBreakTransformer` | `twilightforest.block.BlockTFCastleBlock`, `twilightforest.block.BlockTFThorns` | `features/FinalCastleBreakPatch` | `1 + 2` (`FinalCastleBreakPatch.java:142-148`) | Re-points the castle's `Item.onBlockDestroyed` call and the thorn burst call sites to Patchee hooks. |
| `ChestplateFlightTransformer` | `ic2.core.item.armor.ItemArmorQuantumSuit` | `features/ChestplateFlightPatch` | `SITE_COUNT = 1`, `SNEAK_SITE_COUNT = 1` (`ChestplateFlightPatch.java:238-244`) | Rewrites the hover jump clamp, adds a descent store after IC2's own `-0.1` store, adds the hold-altitude branch and a ground guard. |
| `GraviSuiteFlightTransformer` | `gravisuite.ItemAdvancedJetPack` | `features/GraviSuiteFlightPatch` | `SITE_COUNT = 1` (`GraviSuiteFlightPatch.java:269`) | The same three flight edits for GraviSuite's jetpack. |
| `HandshakeModListTransformer` | `cpw.mods.fml.common.network.handshake.FMLHandshakeServerState$2` | `features/HandshakeModListPatch` | one call site, the `accept` entry | Inserts `ALOAD 1 / ALOAD 2 / INVOKESTATIC SuperTankHandshake.observe` before the method's first instruction. Frames kept; `COMPUTE_MAXS`. |
| `FishTrapShiftClickTransformer` | `gtPlusPlus.core.container.ContainerFishTrap` | `features/FishTrapShiftClick` | one method, `func_82846_b` / `transferStackInSlot` | Replaces the whole method body with a call to the Patchee hook; GT++'s original body never calls `Container.mergeItemStack`, so it is a no-op for movement. Config-gated at class load by `enableGtppFishTrap`. |
| `FlightGravityTransformer` | `micdoodle8.mods.galacticraft.core.util.WorldUtil` | `features/FlightGravityPatch` | `SITE_COUNT = 1` | Replaces the pull `getGravityForEntity(Entity)` returns with the Overworld's `0.08` while the player is off the ground with hover flight engaged. One `ALOAD 0 / INVOKESTATIC / IFEQ` insert after the provider test's `ifeq`, returning `0.08` on the taken path; the Overworld, Nether and End jump past it. Switch: `enableFlightGravityCancel`. |
| `BootsJumpBoostTransformer` | `thaumcraft.common.lib.events.EventHandlerEntity` | `features/BootsJumpBoostPatch` | `SITE_COUNT = 1` | Swaps the `0.2750000059604645d` added to `motionY` in `playerJumps(LivingJumpEvent)` for a hook call that answers `0.0` while hover mode is on and the literal otherwise. Switch: `enableBootsJumpBoostHoverSuppress`. |
| `BogoSorterTeamWalletTransformer` | `com.cleanroommc.bogosorter.compat.VendingMachineCompat` | `features/BogoSorterTeamWalletPatch` | one `GETFIELD` in `canUseTeamWallet` | Renames the `soloTeam` read to `allowSoloTeamWallet`, but only when the shipped `VMConfig$TeamSettings.class` declares the new field and no longer declares the old one. No method added or removed; frames kept. No `Feature` and no config key: it reads only the master switch. |

`GraviSuiteFlightTransformer` has no `Feature` class. It reads the three chestplate switches through
`ChestplateFlightSettings.current()` (`GraviSuiteFlightTransformer.java:74-85`), so the three registered
`Chestplate*Feature` classes are its config and banner surface. That is why the banner has no `graviSuite` field.

`BogoSorterTeamWalletTransformer` has no `Feature` either, and no config key: it reads only the master `enabled`
key through `BogoSorterTeamWalletSettings`, because BogoSorter's class loads before Forge's config exists. It
renames one field read, `soloTeam` to `allowSoloTeamWallet`, after reading the shipped
`com/cubefury/vendingmachine/VMConfig$TeamSettings.class` with ASM. If that class still declares `soloTeam`, does
not declare the new field, or is absent, the bytes are returned untouched; an already-renamed read is reported as
upstream-fixed and the hotfix stays inactive.

### What the handshake patch does

FML reads the joining client's mod list exactly once, in the HELLO state's `accept`, and then keeps no copy. The
patch adds one call at the top of that method, `SuperTankHandshake.observe(ctx, message)`. The hook records, per
connection, whether that list named `patchee`, in `ClientModPresence` — a weak map keyed by the Netty
`NetworkManager`, so the entry dies with the connection. Nothing else changes: the vanilla branch, the message
handed on and the state returned are untouched.

That is why a stock client is unaffected. The hook only reads the list. A client without Patchee is recorded as
"no", and a connection never seen also answers "no", so the Super Tank clear never runs for it and GregTech's own
debuff and timer stand. Whether to clear is a separate decision in `SuperTankFeature`, taken from
`SuperTankDecision.shouldClear`.

The target is FML's own **server-side** handshake handler. A dedicated server runs it for the joining client's
handshake; on a client the class only exists for the integrated server, so this patch adds no client requirement
and no packet channel. A stock client is not asked for anything and not sent anything.

## The contract

Every transformer follows the shape in `LightOverlayTransformer.java:53-117` and
`TeamChunkCapTransformer.java:43-71`:

1. `basicClass == null` → return `null`.
2. Name is not the target → return the input unchanged. Check both `transformedName` and `name`; the loader can
   pass either.
3. Wrap the work in `try { ... } catch (Throwable)`. Log ERROR and return the original bytes. A transformer runs
   inside the class loader; a throw would take the game down. The logging call is itself wrapped, because logging
   must not be the reason a class fails to load.
4. Read the switches. Forge's config does not exist yet, so the transformer's `*Settings` class parses
   `config/patchee.cfg` itself (`LightOverlaySettings.read()`, `TeamChunkCapSettings.read()`), using
   `new File(new File(System.getProperty("user.dir", "."), "config"), "patchee.cfg")`, the `B:key=true` /
   `I:key=0` format, and the documented defaults.
5. Match the exact byte shape. Success: log the site count and return the patched bytes. Already patched: return
   the input. Any other shape: log ERROR, dump what was seen where supported, return the original bytes. The target
   class is left exactly as it ships.
6. Be idempotent. A second pass over patched bytes must detect the patch and return the input unchanged.

A transformer never adds, removes or renames a method. `LightOverlay` changes operands only. `TeamChunkCap` injects
three instructions per return site and leaves the class's own frames alone. `FinalCastleBreak` re-points calls.
`ChestplateFlight` and `GraviSuiteFlight` replace or append stores and add one guarded branch. `FlightGravity`
inserts one hook call and one conditional return after the provider `ifeq`, and adds exactly one `F_SAME` stack map
frame. The insert sits after the `ifeq`, so the branch skips it; the branch target instruction is unchanged and only
its byte offset moves. `BootsJumpBoost` swaps one literal for a call.

## What a transformer cannot know

- **Forge config.** `Configuration` is created in `preInit`, long after the class loads. Hence the `*Settings`
  readers. They and `Config` must read the same key constants or the two views drift.
- **`Toggles`.** The snapshot is built in `preInit`. A transformer may read a static holder that a feature later
  republishes; that is exactly what `TeamChunkCap` does. The transformer seeds the holder from the file, and the
  feature's arm step overwrites it with the authoritative values (`TeamChunkCapFeature.java:143-163`).
- **The side, reliably.** A transformer may run on either side; the target class's presence is the practical
  signal. Do not put a side policy in a transformer; put it in the feature step.
- **`isArmed()` at patch time.** `HandshakeModListTransformer` reads `SuperTankFeature.isArmed()`; its target
  class only loads at the first login, after `preInit`, so an unarmed run silently means "every client is
  stock" — the Super Tank clear is then off, and nothing breaks.
- **That it ran.** A class can be present and unpatched. Log a site count, set a `patchApplied` flag only on a real
  match, and let the feature's arm line and the self-test confirm.

## Load order

1. FML discovers coremods before it constructs mods.
2. `injectData` runs during loading.
3. The transformers are installed and fire as classes load, not at a lifecycle event.
4. Every mod's `preInit`, then every mod's `postInit`, then server start.

The order **between two coremods is not a contract**. GregTech reads `config/GregTech/Pollution.cfg` in its own
coremod's static initializer, and FML runs that before Patchee's `injectData`, so Patchee's rewrite lands after the
read and takes effect on the next boot. The postInit step covers the current boot. Do not try to move the write
earlier; there is no earlier hook.

Two jars with the same `modid` abort the boot with a duplicate-mod error. There is no "last one wins".

## Testing a patch

| Layer | Proves |
|---|---|
| Synthetic bytes (`*PatchTest`) | Site count, instruction sequence, idempotence, non-target pass-through, wrong-shape failure. |
| `tools/matcher-check/` | The same against the jar the pack ships (`8/8`, `10/10`, `18/18`). |
| `./gradlew runServer` | The JVM verifier accepts the patched class in a real load. |
| `SelfTest` | The patched behaviour on real objects. |

A matcher that never fires is silent. That is why every layer asserts a count rather than "no exception". The exact
commands are in [../dev/TESTING.md](../dev/TESTING.md).

## Adding one

1. `asm/YourTransformer.java` — gate, catch, settings, patch, log, original bytes on doubt.
2. One line in `FMLPlugin.getASMTransformerClass()`.
3. `features/YourPatch.java` — match, edit, return a state and a site count; never throw.
4. `features/YourSettings.java` — only if the transformer needs a value.
5. A `Feature` for the switch, banner, runtime listener and self-test.
6. `*PatchTest`, a matcher tool if the jar is available, a `SelfTest` check.

The worked version is [../dev/ADDING-A-FEATURE.md](../dev/ADDING-A-FEATURE.md).

## See also

- [PIPELINE.md](PIPELINE.md) — where the `Feature` half runs.
- [SIDES.md](SIDES.md) — which side a patch affects.
- [../ops/GTNH-INTERNALS.md](../ops/GTNH-INTERNALS.md) — names and `javap`.
