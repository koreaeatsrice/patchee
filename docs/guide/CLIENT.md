# Mods YOU (the player) can add — all of them optional

For a player or owner deciding whether to put Patchee on a client. It lists what a client copy adds, what it does not, and which mods are optional.

## The short version

> **You do not need to install anything to join.** Patchee runs on the server.
> A client without the jar is out of step with the server where a fix needs your
> own game to do something: the height hold does not work at all, and sand and snow
> break at the old speed, for example. The tank debuffs are **not** on that list: a stock client is
> in step because the server leaves GregTech's own debuff and timer alone, so it
> wears off as it always did (up to ten minutes after you put the tank down).
> The list below says what each fix does for your own game.
> A client copy is also what makes NEI's F7 overlay mark only blocks with no block light (block light 0) and brings the Twilight Forest
> break speeds to your own game; without it you just keep NEI's stock overlay and the plain 1.7.10 break speeds
> for those blocks, with no mismatch. Blocks built into
> microblocks, shapes, covers or tiles follow the same rule.
> Everything here is optional.

The **Primordial Pearl seed** recipe is one case where a client copy changes what you see. A stock client shows an empty result slot for it; clicking that slot still sends the click and the server crafts the seed, then the client resyncs the window. With Patchee on the client the result and the NEI page show normally.

The **flint block** recipe works the other way round: the Compressor is server-authoritative, so a stock client can still craft nine flint into the block; a client that has Patchee also sees the recipe in NEI.

## The optional list

These are allowed on the server, and each one only changes things on **your** computer.

| Mod | What it does for you | Do you need it? |
|---|---|---|
| **Patchee** (this mod) | Makes your own game match the server: the tank debuff is cleared on your screen — without the jar that debuff is GregTech's own and in step, because the server leaves its debuff and timer alone, so it wears off as it always did (up to ten minutes after you put the tank down) — and sand and snow break at the speed the server uses. It also makes NEI's F7 light overlay mark only blocks with no block light (block light 0) instead of NEI's fixed levels. Only block light is gated: a torch stops a mark, a block under open sky is still marked. NEI 2.8.176 has four overlay styles (X, CONNECTED, SQUARE, PUFFERFISH), and all four mark at that level; the colours are NEI's own — yellow and red on X, CONNECTED and SQUARE, white and pink on PUFFERFISH. That number is raised by one before it is written, so at 0, with the X, CONNECTED or SQUARE style, a marked block under open sky is yellow and one with no sky light — a cave or the Nether — stays red; PUFFERFISH uses its own white and pink pair for the same split. The patch finds the two light comparisons by bytecode shape and works on NEI 2.8.176-GTNH and 2.8.178-GTNH; another shape is left exactly as it ships. With **InventoryBogoSorter** installed, the Fish Trap's move hotkeys (space/alt/ctrl-click) work from the server jar alone; sorting the trap's output with middle-click (and the sorter's sort button in that GUI) needs Patchee on the client too. It also makes the IC2 Quantum Chestplate rise and sink at the same speed in hover mode, makes the GraviSuite jetpack rise and sink at the same speed in hover mode, and holds your height when you press sneak and jump together (it no longer climbs on IC2 or sinks on GraviSuite). Those mods send your key state to the server, so that half works on both sides; the same jar on your client keeps the two in step. Player motion is worked out on your own computer, so the height hold only happens in game when the jar is in your client pack as well as on the server. Without it, the only parts out of step are the height hold, which does not work at all, sand and snow break speed, and F7, which marks more blocks than can really spawn. The two sides must agree: the server clears for any player whose client reports Patchee, whatever that client's own setting is, so turning the client setting off alone leaves you seeing a debuff the server has already cleared. | Only if you want your client in step with the server. |
| **VeinMiner** (client side) | Adds the vein-mining hotkey and a settings menu. The server runs VeinMiner too; **without** your client copy you can still vein-mine — type `/veinminer mode sneak` once (again after a server restart), then sneak while mining. | Only if you prefer a hotkey over sneaking. Get the Minecraft **1.7.10** file (VeinMiner 0.36.0) from its CurseForge page. |

*(More optional client mods will be listed here as we add them. Nothing here is required to join.)*

## How to add a client mod safely

1. **Close Minecraft.**
2. Open **your instance's** `mods` folder (right-click the instance → Open folder → `mods`). This is **not** the server's folder.
3. Put the new `.jar` in. Do **not** unzip it.
4. Start the game.

**Three rules that keep you out of trouble:**

- Only use mods made for **GTNH / Minecraft 1.7.10**. A mod for a newer Minecraft will crash your game.
- Never **replace** a mod the pack already has with a different version — add only what is missing.
- If two files say the same mod name, keep only the newest.

## Why this page exists

We collect the "nice to have but not required" mods here so nobody has to guess. If you want something added to the list, ask an admin first — the server sets the rules.