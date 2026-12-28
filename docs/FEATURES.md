# Features, in detail

The README shows one short line per feature. This page keeps the detail that used to live in those lines. Every switch below is in `config/patchee.cfg`; the full setting descriptions are in [SETTINGS.md](SETTINGS.md).

## JABBA Dolly

The JABBA Dolly picks up Forestry apiaries and bee houses, Gendustry industrial apiaries and MagicBees magic apiaries, with the bees still inside. Switch: `enableDollyFix`.

## Tinkers' mattock

The Tinkers' Construct mattock digs sand and snow at shovel speed, and the drops come with it. Switch: `enableMattockFix`. The speed half is measured by the client, so a stock client keeps the old speed.

## GregTech tanks and chests

The four effects (hunger, slow legs, slow mining, weakness) are cleared for a player whose client also runs
Patchee, while a Super Tank or Super Chest is carried — empty or full. GregTech's own potion lasts up to ten
minutes, so an emptied tank used to keep the debuff after its contents were gone. A client without Patchee is
never touched: it keeps GregTech's own debuff, which fades on GregTech's timer. There is no packet channel, so
clients stay optional. Switch: `enableSuperTankFix`.

## Glass cuts

Chisel's Transparent Technical Block (the metal-mesh `technical2` block) is metal, not glass, so breaking it no longer triggers Blood Arsenal's Bleeding and Blindness. Real glass (vanilla, Chisel glass, stained glass, EFR tinted glass) still cuts a player wearing no armour, and armour protects; the threshold is `glassBreak.minArmourPieces`. Server-side only: clients need nothing. Switch: `enableGlassBreakFix`.

## VeinMiner

Patchee rewrites VeinMiner's settings at every server start, so only sand (both kinds), clay and gravel can be vein-mined, 64 blocks at most. The client-side hotkey is optional: without it, type `/veinminer mode sneak` once after each server start and sneak while mining. Switch: `enableVeinConfig`.

## NEI F7 overlay

Client-side only. NEI 2.8.176 has four overlay styles: X, CONNECTED, SQUARE and PUFFERFISH. Patchee sets only the light level the overlay marks at. That level gates block light, not sky light: a block is marked only when its block light is 0 (at the default). A torch or any other block light stops a mark. A block under open sky has block light 0, so it is still marked. The colours are NEI's own: yellow and red on X, CONNECTED and SQUARE; white and pink on PUFFERFISH. Both comparisons move with the number: the block-light gate that decides whether a block is marked, and the sky-light threshold at which the X, CONNECTED and SQUARE styles draw a marked block in yellow rather than red. The level is raised by one before it is written, so at 0, with the X, CONNECTED or SQUARE style, a marked block under open sky is yellow and one with no sky light — a cave or the Nether — stays red; PUFFERFISH uses its own white and pink pair for the same split. The patch finds the two light comparisons by bytecode shape and works on NEI 2.8.176-GTNH and 2.8.178-GTNH; another shape is left exactly as it ships. If this NEI does not define that class, the transformer never sees it and nothing is patched; the step logs one not-present line instead of the armed line. Without the jar, F7 marks more blocks than can really spawn. Switch: `enableLightOverlayTweak`.

## Twilight Forest

After a player kills the Snow Queen (the Glacier progression), checked per player on every break:

- Aurora blocks (block, pillar, slab, double slab), Weathered Deadrock (metas 0-2) and the Final Castle set break in at most 10 ticks (a floor of 0.1 per tick, never a slowdown).
- Castle bricks stop draining pickaxes 16x as fast, and the thorn wall stays broken instead of growing back.
- Shears cut arctic fur in 5 ticks, for anyone, progression or not.
- The same 10-tick rate applies inside Forge Multipart microblocks, ArchitectureCraft shapes, Carpenter's Blocks covers and LittleTiles tiles. ArchitectureCraft shapes also area-mine with the Tinkers' hammer; the other three keep their own tool.

The faster break is only seen on a client that has Patchee; the server half is what keeps the two in step. Switches: `enableAuroraBreak`, `enableFinalCastleBreak`, `enableArcticFurBreak`.

## Lapis Caelestis

ExtraUtilities' Lapis Caelestis block (`ExtraUtilities:greenscreen`, all 16 variants, Albus included) is marked pickaxe-harvestable on the server, so the Tinkers' Construct hammer's 3x3 area-mine includes it. Level 0 accepts any pickaxe and changes no drop rule for a stack that is not a pickaxe; on a client that runs Patchee a pickaxe now breaks it at the harvest-speed rate instead of the slower bare-hand rate, while a stock client keeps the old speed. The block is found by registry name, so ExtraUtilities is not a hard dependency: absent, the log says the fix was skipped. The hammer fix needs nothing on the client; only the faster break does. Switch: `enableGreenscreenHammer`.

## ServerUtilities

Server-side only. A team gets its best member's own per-rank chunk limit, never the sum: four ordinary players get one player's 1500 / 500 instead of 6000 / 2000. A member whose rank carries higher numbers (an admin) keeps them, and a player on their own is not affected. Switch: `enableTeamChunkCap`.

## ServerUtilities display ranks

Server-side only, for every player. `/pickrank` (also `/title` and `/ranktag`) lists the ServerUtilities rank tags the player has actually earned, highest priority first, and shows whether chat is using the automatic tag or a picked one. `/pickrank <rank>` saves that rank's `serverutilities.chat.name_format` as the player's own override; `/pickrank auto` (or `reset` / `clear`) removes it and returns to the automatic highest-priority tag. Only the player's own earned ranks are accepted, so an ordinary player cannot pick the admin or staff tag. Novice — the bottom rung of the playtime ladder, rank id `player` — is never offered to a player without operator rights, and naming it is refused: it is the one tag that would hide the playtime rank the ladder already gave them. A Novice tag saved before this rule is cleared on that player's next login while the saved tag is still the Novice one, so chat falls back to their own rank; an operator keeps whatever they picked. An operator may pick any rank `/pickrank` can set, Novice included. Tab completion offers `list`, `auto` and the caller's own rank ids — never Novice for a player without operator rights. ServerUtilities must have `override_chat=true` (GTNH sets this); otherwise chat ignores the format. Switch: `enablePickRank`.

## GregTech pollution visuals

The server always sends every client GregTech's real pollution number. Patchee never changes that packet, in any setting.

Hiding the visuals is a job for the client. On a client that runs Patchee, the default-on switch `enablePollutionNoVisuals` turns GregTech's own `Pollution Fog` and `Pollution Dirt` render flags off in memory every tick. When `config/GregTech/Client.cfg` already exists, it also sets those two lines to `false` there, with a timestamped `.bak`, and touches only those two lines. The keys are `Pollution Fog` and `Pollution Dirt`; the writer keeps whichever spelling the line already has — `B:"Pollution Fog"` / `B:"Pollution Dirt"` on newer builds, or the older `B:renderPollutionFog` / `B:renderDirtParticles` — and does not rename anything.

It also keeps GregTech's five block-tint tables empty: standard blocks, liquids, double plants, crossed squares and vines. So grass, leaf, water and flower tints are not drawn. GregTech can rebuild its tint tables when a world loads, so the guard checks them on every client tick and empties them again.

The fog colour shift has no flag of its own: GregTech tints the fog from a per-tick pollution value, that value is only refreshed while the dirt particles run, and so the `Pollution Dirt` flag being off is what keeps the colour shift away too.

A dedicated server does nothing here and logs `[PollutionVisuals] dedicated server - no client renderer, skipped`.

The one honest caveat: a client without Patchee still draws GregTech's own smog when its pollution is high enough, because the real number really is sent to it. These flags only help players who install Patchee. With `enablePollutionNoVisuals=false`, the plant and water tints return on that client, but fog and particles stay off while the separate default-on `enablePollutionNoNegatives` is on.

Pollution itself keeps running in full on the server: production, accumulation, decay, chunk storage, damage, sour rain, vegetation, scanners, the pollution detector and every machine reading it keep their exact numbers. It does not edit `Pollution.cfg` and does not touch the world. Switch: `enablePollutionNoVisuals` (default `true`).

## Enriched fertilizer

4 fertilizer + 1000 L fertilizer liquid makes 1000 L enriched fertilizer, in a Chemical Reactor or Large Chemical Reactor (LV, 1 second). The pack's own recipe is untouched. A server-only install still crafts it; a client that has Patchee also drops the NEI recipe cache so the recipe shows up in NEI. Switch: `enableEnrichedFertilizerRecipe`.

## Primordial pearl seed

1 Thaumcraft Primordial Pearl (the Eldritch Object at metadata 3) crafts into 1 CropsNH Primordial Berry seed with 1/1/1 stats, already scanned so the stats show at once. Only that exact metadata matches; the Eldritch Eye, Crimson Rites, Runed Tablet and Eldritch Obelisk Placer do not. The recipe is a normal crafting-grid recipe. A client that also has Patchee sees the result and the NEI page. A stock client sees an empty result slot; clicking it still sends the click and the server crafts the seed, but the client then resyncs the whole window. Needs Thaumcraft and CropsNH; if either mod is not installed the recipe is skipped with one log line. If a mod is loaded but its item is missing, the feature logs an ERROR and leaves the recipe out; only a mod that is not installed is an INFO skip. Switch: `enablePrimordialPearlSeedRecipe`.

## Flint block compressor

Nine vanilla flint compress into one Chisel Block of Flint (`chisel:flintBlock`, metadata 0) in a GregTech Compressor, at 2 EU/t for 300 ticks (15 seconds). Chisel ships the block but registers no recipe for it, so before this feature the Block of Flint could not be made. The feature only adds; it never changes Chisel's or GregTech's own recipes, and it reads the Compressor map first so a second copy is never added. Needs GregTech and Chisel (both ship with GT:NH). A server-only install still crafts it; a client that has Patchee also drops the NEI recipe cache so the recipe shows up in NEI. Switch: `enableFlintBlockCompressorRecipe`.

## Fish Trap

The HarvestCraft Fish Trap works with InventoryBogoSorter: space+click moves all, alt+click moves the same item, ctrl+click moves one, and middle-click sorts the 18 output slots. Bait from your inventory goes into the trap's bait slot. The move hotkeys work from the server jar alone; middle-click sorting and the sorter's sort button in that GUI need Patchee on the client too. Plain shift-click already works in Pam's trap: bait goes in and fish come out; GT++'s trap is a different container, covered below. Switch: `enableFishTrapMoves`.

## GT++ fish trap

GT++'s fish trap ignores plain shift-click, so Patchee puts the stock vanilla move back at class load and registers the trap with InventoryBogoSorter, and the trap still takes no input. Switch: `enableGtppFishTrap`.

## GregTech pollution settings

GregTech pollution stays on, but nothing comes of it. Patchee rewrites `config/GregTech/Pollution.cfg` with `Activate Pollution=true` and the four effect limits at 2147483647, so pollution still builds up and fades but no effect threshold is ever reached. Only those five lines change, and the original is kept next to it as a timestamped `.bak`. GregTech reads that file in its own coremod before Patchee can run, so the file change takes effect on the next boot; the same five values are forced in memory after GregTech loads, which is what fixes the current boot, so a read-only file or a hand edit cannot bring the effects back. On a client it also turns the pollution fog and dirt particle flags off, in memory and in `config/GregTech/Client.cfg` once that file exists, but it does not empty the block-tint tables: plant, grass and water tints need `enablePollutionNoVisuals`. Switch: `enablePollutionNoNegatives`.

## IC2 and GraviSuite jetpacks

In hover mode the Quantum Chestplate sits halfway between the Advanced Nano and creative flight. Its jump rises at 0.2875 blocks a tick, which is 5.75 blocks a second, and its sneak sinks at the same 0.2875. That is halfway between the Advanced Nano's stock 0.2 (4 blocks a second) and vanilla creative flight's 0.375 (7.5 blocks a second), so up and down match and the better suit is faster than the Advanced Nano. Stock IC2 was 0.1 up and -0.1 down. Sideways is untouched at 0.089 a tick, and a hover with no key held still sinks at 0.025 (or 0.0 when Hodgepodge's hover fix is on).

GraviSuite's Advanced Jetpack and Advanced Nano Chestplate keep their own hover vertical speed: 0.2 up and -0.2 down. Patchee no longer changes it. The old trim to 0.1156 is gone, because it made the Advanced Nano faster than the Quantum and put the tier order upside down. Sideways hover is still 0.1156, untouched. Sneak plus jump now holds your height exactly, on both suits: the tick's vertical motion is set to zero at the end of the hover block rather than capped, so no leftover planet pull can sink you. With hover off, a crouch jump is a plain jump; with hover on, sneak plus jump holds instead of hopping. Standing on the ground with hover on is still not counted as flying. GraviChestPlate is a different item on its own creative-flight path and is untouched.

Both mods send key state to the server, so both sides apply it; the same jar everywhere keeps them in step. IC2's stock -0.1 literal stays in its class for mixins that match it by value; it is not there for Hodgepodge, whose hover fix targets -0.025f on that method. Switches: `enableChestplateHoverLift`, `enableChestplateGroundGuard`, `enableChestplateHoldAltitude`.

## Galacticraft gravity and hover flight

Galacticraft's helper returns `0.08 - provider.getGravity()`. The planet's own gravity is 0.062 on the Moon and 0.075 in orbit, so the pull it subtracts there is about 0.018 and about 0.005; the Overworld subtracts the full 0.08 and is untouched. The value used to move the player and the value stored for the next tick are not the same one: the suit writes `motionY` on its armor tick, `moveEntity` consumes it, then the pull is subtracted and `motionY` is scaled by 0.98.

With the pack's Hodgepodge hover fix, which moves IC2's no-key hover target to 0.0, an idle hover in the Overworld moves 0.0 every tick and stores -0.0784. Unpatched on the Moon the same hover moves 0.0 and -0.0176 on alternate ticks, an average of 0.0088 a tick: the tick after the stored -0.0176 starts from -0.0176, not from 0.0, moves -0.0176 again and stores -0.0349, and that -0.0349 opens IC2's `motionY < -0.03` re-trigger, which resets the following tick to 0.0. That is the sink the owner reports. The sneak ramp shows the same split, from an idle hover to the -0.2875 sink: about 5 ticks in the Overworld, about 20 ticks on the Moon unpatched, about 5 ticks patched. These per-tick figures are derived from the constants in the bytecode, not measured in a live game.

While the player is off the ground and the chest slot holds a hover-mode chestplate (IC2 Quantum or Jetpack, GraviSuite GraviChestPlate levitation or Advanced Jetpack hover) or creative flight is on, that pull is replaced by the Overworld's 0.08, and the `IArmorGravity` armor loop is skipped while the replacement is in force. Patched, the Moon moves 0.0 every tick and stores -0.0784, the same as the Overworld. 0.0 was rejected: a 0.2875 climb then coasts 0.2875/(1-0.98), about 14.4 blocks, and holds altitude there, and a path that is already gravity-free never comes down. Creative flight and GraviChestPlate levitation are already gravity-free — `EntityPlayer.moveEntityWithHeading` saves `motionY`, calls super where the pull is applied, and restores saved*0.6 — so the `capabilities.isFlying` clause is defensive, for mods that do not restore. Walking and falling without hover are unchanged, and so are the Overworld, the Nether and the End: the check sits inside Galacticraft's own provider branch, so a non-Galacticraft world never reaches it. Galacticraft's gravity read runs on both sides, so the class is patched on both sides; put the same jar on both. The cost: a jump with hover mode on, in a Galacticraft dimension, now falls at the Overworld pull instead of the planet pull, and if the hover clamp fires on every tick the Quantum Suit also spends EU on every tick, so the drain there is higher than before. Switch: `enableFlightGravityCancel`.

The trigger is the hover flag alone. Two things a player would expect to matter — the suit's charge and IC2's jetpack toggle — are not read, so an airborne player whose suit is out of charge, or whose jetpack toggle is off, still counts as hovering and falls at the 0.08 Overworld pull in a Galacticraft dimension: about 0.018 lost on the Moon, about 0.005 in orbit. The flag is the only signal every suit shares. The ground guard does not block the mode key: it is injected at the entry of `ItemArmorQuantumSuit.useJetpack`, which `onArmorTick` calls after the block that writes `hoverMode`, so a player standing on the ground can still toggle hover on and off.

Thaumcraft's Boots of the Traveler add 0.275 to `motionY` on a jump, from `EventHandlerEntity.playerJumps`. `jump()` runs only on the ground and only with `jumpTicks == 0`, so with hover mode on every ground jump — walking and sprinting both — loses that 0.275. What that costs you: with hover mode on, a jump climbs about 1.25 blocks on a planet instead of about 9.4, and about 1.25 in the Overworld instead of about 3.1, because the switch is not dimension-gated and the impulse is gone from every ground jump; the fall then follows the Overworld pull. That is the switch working as specified, and turning hover off restores the climb. With hover off the value stays 0.2750000059604645, bit-identical. A jump in water never fires the event, so nothing changes there. Step height, the forward push (0.055 on the ground, 0.01375 in water — `0.055 / 4`), the jump factors 0.05 and 0.03 and the fall-distance trim of 0.25 are not touched. `EntityLivingBase.jump()` raises `LivingJumpEvent` on both sides, but a player's jump runs on the client, so the client is where the 0.275 is added; Thaumcraft registers the handler on `MinecraftForge.EVENT_BUS` from its `@Mod` class, so the handler is patched on both; put the same jar on both. Hover state is read from the chestplate's own NBT: `hoverMode` on IC2's Quantum Suit and Jetpack, `isLevitationActive` on GraviChestPlate, `isHoverActive` on the Advanced Jetpack and Advanced Nano. An item that stores its mode under another key is not covered, and IC2's Nano Suit has no hover mode. Switch: `enableBootsJumpBoostHoverSuppress`.

## End fight reset

Server operators can put Hardcore Ender Expansion's dragon fight back the way a fresh End starts, without deleting the dimension. Run `/resetendfight`; there is no argument. Switch: `enableEndFightResetCommand`.

It is operators only: the command needs permission level 2 and also checks that a player sender is a real server op, so a non-op player is told nothing about the world. Console and command blocks are allowed; a non-player sender (console or command block) is trusted according to its own permission-level answer. HEE must be installed; without it the command is registered but only says there is no fight to reset. It also refuses while an Ender Dragon is still alive, because resetting a live fight would leave two dragons.

A reset changes only the fight's own footprint and HEE's saved fight counters. It clears the saved exit portal and egg (the bedrock ring, the end portal blocks, the plug, the central bedrock pillar, the four torches and the dragon egg), and it never touches a block outside that exact footprint. It then rebuilds the healing crystals on the bedrock anchors the world generator left on top of the obsidian spikes, spawns a fresh dragon at 0 128 0, resets HEE's `DragonSavefile` fight state (crystal keys, players in the temple, the destroy-End flag, temple destruction, the death counter (incremented), the dead flag and the last dragon chunk) and calls `forceSave`. Like HEE's own Temple Caller reset, each run counts as one more dragon death, so the dragon's maximum health can rise by 15 per reset, up to +90. Because HEE seeds newly generated End chunks from the death count, terrain generated for the first time after a reset can differ from terrain generated before it; existing chunks and machines are untouched. The rebuild scans generated chunks within 144 blocks of the island centre for bedrock caps with air above; a cap a player has built over, or one in a chunk that was never generated, cannot be recovered. If HEE's saved last dragon chunk is stale after a restart, the command loads the on-disk fight arena around 0,0 and refuses rather than spawn a second dragon when HEE still says the dragon is alive. A crystal that was still loaded keeps its original break type (TNT, BARS or BLAST). HEE's own wipe also clears its separate energy savefile; this command leaves that file alone because the End itself is not regenerated. No chunk, region file or dimension is deleted or regenerated.

The honest caveat: a destroyed crystal's break type (TNT, BLAST or BARS) is a random bit that only ever lived on the dead entity, so it cannot be recovered. Rebuilt crystals use BLAST, or BARS where the spike's iron bars survived. Only the break effect differs; HEE's healing and anger logic counts crystals, not their types.

