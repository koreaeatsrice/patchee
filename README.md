# Patchee

> [!WARNING]
> The majority of this project was written by a Large Language Model (LLM). While prompted, built, and tested for reliability, please take note of this before downloading and using this mod.

> [!NOTE]
> Constructive criticism is desired and greatly appreciated. I make no claims to be a bona fide Software Engineer nor pretend that this project makes me one.

[![Release](https://img.shields.io/github/v/release/koreaeatsrice/patchee?label=release)](https://github.com/koreaeatsrice/patchee/releases)
[![Build](https://img.shields.io/github/actions/workflow/status/koreaeatsrice/patchee/ci.yml?branch=main&label=build)](https://github.com/koreaeatsrice/patchee/actions/workflows/ci.yml)
[![License](https://img.shields.io/github/license/koreaeatsrice/patchee)](LICENSE)
![Minecraft](https://img.shields.io/badge/Minecraft-1.7.10-3f9d3f)
![GTNH](https://img.shields.io/badge/GT%3ANH-server--side-2f6f9f)

A server-side GT:NH (1.7.10) mod that fixes other mods at load time without touching their jars, so clients need nothing to join.

## Features

- **JABBA Dolly** — moves Forestry, Gendustry and MagicBees bee housings with their bees.
- **Tinkers' mattock** — digs sand and snow at shovel speed, with drops.
- **GregTech tanks and chests** — carrying one, empty or full, gives no debuffs on a Patchee client; a stock client keeps GregTech's own.
- **Glass cuts** — Chisel's Transparent Technical Block never cuts, but real glass still does.
- **Lapis Caelestis** — ExtraUtilities' greenscreen is area-mined by the Tinkers' Construct hammer; on a Patchee client a pickaxe breaks it faster.
- **VeinMiner** — mines sand, clay and gravel only, 64 blocks per vein.
- **NEI F7 overlay** — on the client, marks only blocks with no block light; a torch stops a mark.
- **Twilight Forest** — after the Snow Queen, aurora, deadrock and castle blocks break in 10 ticks.
- **ServerUtilities** — a team gets its best member's per-rank chunk limit, never the sum.
- **ServerUtilities rank tags** — players pick an earned chat rank with `/pickrank`; unearned admin tags are refused.
- **End fight reset** — operators can respawn HEE's dragon and crystals in place, never wiping DIM1.
- **GregTech pollution visuals** — the server sends real pollution numbers; clients running Patchee hide the smog, fog, particles and plant tints.
- **Enriched fertilizer** — the old Chemical Reactor recipe works again, making 1000 L enriched fertilizer.
- **Primordial pearl seed** — one Thaumcraft Primordial Pearl makes one 1/1/1 CropsNH Primordial Berry seed.
- **Flint block** — a GregTech Compressor turns nine flint into one Chisel Block of Flint.
- **Pam's fish trap** — the sorter's move hotkeys work in the trap; plain shift-click already moves bait in and fish out.
- **GT++ fish trap** — plain shift-click empties caught fish into your inventory, and the sorter's move hotkeys work.
- **GregTech pollution settings** — stays on, but the four effect limits are maxed, so no downsides.
- **IC2 and GraviSuite jetpacks** — the Quantum rises and sinks at 5.75 blocks a second, halfway between Advanced Nano's 4 and creative's 7.5.

## Bug fixes

- **BogoSorter team wallet** — on GT:NH 2.9.2, coin drop-off crashes because BogoSorter reads a renamed Vending Machine field; this remaps that read. It turns itself off once BogoSorter is fixed.

## Install

1. Download `patchee-<version>.jar` from [Releases](https://github.com/koreaeatsrice/patchee/releases). Take the plain jar, not `-dev`.
2. Drop it into the server's `mods` folder.
3. Restart the server.

Full steps and the log lines to expect: [docs/INSTALL-SERVER.md](docs/INSTALL-SERVER.md).

## Client (optional)

Players join with nothing. On a client that runs Patchee the tank debuffs are gone, even with an empty tank. A client without the jar gets GregTech's own behaviour: debuffed while carrying a tank or chest with contents, fading on GregTech's timer after the contents are gone — up to ten minutes. No new channel is added and nothing is required on the client. Without the jar a client also sees the old Twilight Forest break speed; the F7 overlay only works with the jar installed. A client without the jar still sees GregTech's pollution smog when pollution is high enough, because the server sends the real number. Per-mod detail: [docs/CLIENT-MODS.md](docs/CLIENT-MODS.md).

## Config

Each feature has its own switch in `config/patchee.cfg`, plus the master `enabled` switch. The temporary bug fixes under [Bug fixes](#bug-fixes) have no per-feature switch; they run while `enabled` is on. Keys, defaults and caveats: [docs/SETTINGS.md](docs/SETTINGS.md).

## Docs

- [Feature detail](docs/FEATURES.md)
- [Settings](docs/SETTINGS.md)
- [Server install](docs/INSTALL-SERVER.md)
- [Client mods](docs/CLIENT-MODS.md)
- [Troubleshooting](docs/TROUBLESHOOTING.md)

Contributing: start at [docs/README.md](docs/README.md); AI agents read [AGENTS.md](AGENTS.md) first.

## Build

```sh
./gradlew build    # -> build/libs/patchee-<version>.jar
```

## License

MIT — see [LICENSE](LICENSE).

Twilight Forest break speeds were re-implemented from its published source; no Twilight Forest code, art or sound is shipped.
