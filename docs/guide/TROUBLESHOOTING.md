# Troubleshooting

For an owner or player with a symptom. Find it in the first column and do what the third column says.

Find what you see in the left column. Do what the right column says.

| What you see | What it means | What to do |
|---|---|---|
| Patchee is not in the in-game mod list | The game did not load the file. | 1) The jar is in the **server's** `mods` folder, not your own. 2) Its name has no `-dev`. 3) It is a `.jar` file, not inside a `.zip`. |
| The log says nothing about `patchee` at all | Same as above. | Check the file placement, then restart the server **fully** (not "reload"). |
| Log: `[DollyFix] JABBA is not installed — dolly fix skipped` | Your pack does not have that mod. | Nothing. This is normal on smaller packs. |
| Log: `[MattockFix] Tinkers' Construct is not installed — mattock fix skipped` | Tinkers' Construct is not in the pack. | Nothing. |
| Log: `… failed — … left unchanged` | The other mod changed shape. Patchee stepped aside so the server keeps working. | Update Patchee to the newest release. Still failing? Send the log (below). |
| The mattock still digs sand slowly | The mattock fix is off — or Patchee is old. | Check `enableMattockFix=true` in `config/patchee.cfg`. Existing mattocks are fixed by themselves; no need to craft a new one. |
| The Dolly still refuses an apiary | The dolly fix is off — or it is not a supported block. | Check `enableDollyFix=true`. Only the small bee houses work; natural hives and the big Alveary are on purpose not included. |
| Carrying a big tank still makes me sick, or it lingers after the tank is put down | A client without Patchee sees GregTech's normal debuff, and GregTech's potion lasts up to ten minutes after the contents are gone — that timer is GregTech's, not a stuck effect. With Patchee the four effects are cleared while you carry the tank or chest, even when it is empty. | Install the same jar on your client: [CLIENT.md](CLIENT.md). Already on a Patchee client? Check `enableSuperTankFix=true`. |
| Sand and snow break slowly with a mattock | You are on a client without Patchee. The mattock's material list is per side, and break progress is measured by the client. | The drops are already fixed on the server; install the same jar on your client for the speed: [CLIENT.md](CLIENT.md). |
| Log: `[VeinConfig] VeinMiner not installed — skipped` | VeinMiner is not installed on the server. | Nothing — or add VeinMiner to `mods` if you want vein mining ([GETTING-STARTED.md](GETTING-STARTED.md)). |
| VeinMiner still mines everything, or the limits do not change | The VeinConfig fix is off, or VeinMiner is not installed. (Editing `config/veinminer/` yourself will not stick — Patchee rewrites those files at every start.) | Check `enableVeinConfig=true` in `config/patchee.cfg`, then restart and look for `[VeinConfig] wrote …` in the log. |
| Log: `[VeinConfig] MISMATCH: …` | Very unusual — Patchee wrote the settings but VeinMiner's live values do not match them. | Update Patchee to the newest release. If it persists, send the log (below). |
| A big team still claims more than one member's limit | The team rule is off, ServerUtilities is not installed, or Patchee is old. | Check `enableTeamChunkCap=true` in `config/patchee.cfg`, then restart and look for `[TeamChunkCap] armed …`. With the rule on, a team gets its best member's own per-rank limit; if ServerUtilities is not installed there is nothing to apply. |
| Log: `[TeamChunkCap] <class> does not have the shape this patch knows — ServerUtilities left exactly as it ships (<shape>).` | ServerUtilities is a different build than the one this Patchee was verified against, so Patchee left it exactly as it ships (nothing applies). | Update Patchee to the newest release; the log line lists the shape it found. |
| Log: `[TeamChunkCap] ServerUtilities is not installed — team chunk limits skipped` | ServerUtilities is not in the pack. | Nothing — there are no team limits to apply. |
| Still see pollution smog on a client that runs Patchee | The switch is off in that client's own config, or GregTech is not installed on that client. | Check `enablePollutionNoVisuals=true` in that client's `config/patchee.cfg`, make sure GregTech is installed there, restart the client, and look for the `[PollutionVisuals] armed` line in its log. |
| A player without Patchee still sees smog | Expected. The server sends every client the real pollution number, so only clients that run Patchee hide the visuals. | Nothing to fix. A player who wants the smog gone must install the same jar: [CLIENT.md](CLIENT.md). |
| Grass or water still tinted on a client that runs Patchee | The tint tables are only emptied by `enablePollutionNoVisuals`. `enablePollutionNoNegatives` covers only fog and particles. | Set `enablePollutionNoVisuals=true` in that client's `config/patchee.cfg` and restart the client. |
| The F7 overlay no longer draws X-shaped marks | NEI 2.8.176 has four overlay styles: X, CONNECTED, SQUARE and PUFFERFISH, and CONNECTED is the default. The X is one option, not something Patchee sets. | Pick the style you want in NEI's own options. Patchee only changes the light level the overlay marks at, and the patch finds the two light comparisons by bytecode shape and works on NEI 2.8.176-GTNH and 2.8.178-GTNH; another shape is left exactly as it ships. |
| `/pickrank` is not a known command | The feature is off, ServerUtilities is missing, or the server has not restarted since the jar changed. | Check `enablePickRank=true` and that ServerUtilities is installed, then restart and look for `[PickRank] ARMED` in the log. |
| `/pickrank` says I have not earned a rank, or the list is empty | Players can only pick ranks they already have; an admin or staff tag is not a choice for someone without it, and Novice is not a choice for a player without operator rights. | Ask an admin for a higher rank. `/pickrank` lists exactly what you may pick, and a stored tag that is still the Novice one clears on the next login. |
| `/resetendfight` is not a known command, or says it needs HEE | The feature is off, HEE is missing, or the server has not restarted since the jar changed. | Check `enableEndFightResetCommand=true`, install HEE, restart, and look for `[EndFightReset] ARMED`. |
| Two `patchee-…` files in `mods` | It got installed twice. | Delete the older one. Keep only the newest. |
| The sorter hotkeys do nothing in the Fish Trap | The Fish Trap fix is off, or InventoryBogoSorter is missing. | Check `enableFishTrapMoves=true` and make sure the pack has InventoryBogoSorter. The move hotkeys (space/alt/ctrl-click) work from the server jar alone; sorting the trap's output with middle-click (and the sorter's sort button in that GUI) needs Patchee on the client too. Plain shift-click already works. |
| The server will not start after installing | Wrong file or wrong pack version. | Delete the `patchee` jar and start again — the server will come back. Then tell an admin what happened. |
| It worked, then a pack update broke it | A pack update replaces the `mods` folder. | Install the newest Patchee again. Still broken? Send the log. |

## How to ask for help

We want to help — send **these four things**. Copy them, do not retype:

1. Your **Patchee version** — the jar name in `mods`, e.g. `patchee-1.0.0.jar`.
2. Your **GTNH version** — shown on the game's main menu.
3. Your **log**: the file `logs/latest.log`. Search it for the word `patchee`, copy about 20 lines around it.
4. **What you did just before it broke.**

Send it to the [Issues page](https://github.com/koreaeatsrice/patchee/issues) — or hand it to an admin.
**Copy the log text; do not send a screenshot.**