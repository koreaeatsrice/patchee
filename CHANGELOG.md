# Changelog

All notable changes to this project will be documented in this file.
The format is based on [Keep a Changelog](https://keepachangelog.com/) and this project adheres to [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Bug Fixes
- **pickrank**: a player who is not an operator can no longer pick or keep the Novice tag; an operator can pick any rank /pickrank can set
- **flight**: the shift + space hold now zeroes the tick's vertical motion instead of writing a clamp target, at the end of the hover block and only while hover mode is on — for the IC2 Quantum Chestplate and for GraviSuite's Advanced Jetpack and Advanced Nano alike. With hover off, plain jetpack flight and crouch jumps are untouched; with hover on, a crouch jump holds instead of hopping. The old edit could only cap an upward motion, so the leftover pull could still sink the player: the pull is the full 0.08 in every patched dimension, so this was the same everywhere, and Jupiter — a GalaxySpace planet whose provider declares 0.0f — is simply where it was reported. Also fixed: the boot self test compared the Moon's pull with a 1e-9 window and logged FAIL on a correct build; it now uses 1e-6, and the line says two planets (Jupiter and the Moon).

## [1.13.1] - 2026-12-30

### Bug Fixes
- **patches**: locate overlay and single-method targets by shape, not name (#39) ([`f072c33`](https://github.com/koreaeatsrice/patchee/commit/f072c3373dba2ffda5e73b086ca27061beaae71f))
- **ci**: match the real Forge mod-loader log line in the SPT probe (#37) ([`8f6ee17`](https://github.com/koreaeatsrice/patchee/commit/8f6ee175d18a943806bf2ba480866ed7101ae291))
- **ci**: pass the notify message to the box as one base64 word (#36) ([`7c59f9a`](https://github.com/koreaeatsrice/patchee/commit/7c59f9afd54914a0e254714f30df53b46e0681a3))

### Maintenance & CI
- **workflows**: pin actions, clear zizmor findings, add workflow lint ([`f362e81`](https://github.com/koreaeatsrice/patchee/commit/f362e817b0aca932a840c8ae781dc41b63d600a1))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.13.0...v1.13.1

## [1.13.0] - 2026-12-13

### Features
- add operator-only /resetendfight HEE dragon reset (#31) ([`667db9a`](https://github.com/koreaeatsrice/patchee/commit/667db9aa632c3b2b844758d486567d0f1b6a5c0e))

### Bug Fixes
- **flight**: hold altitude with a hover-gated zero floor (#35) ([`dfa88bc`](https://github.com/koreaeatsrice/patchee/commit/dfa88bc933595fcadf0fee02b04cd354f0c9d8db))
- **pickrank**: stop non-operators picking or keeping the Novice tag (#32) ([`7b4e8fe`](https://github.com/koreaeatsrice/patchee/commit/7b4e8fe91eea3c10dabed56056b429e2094d482c))

### Maintenance & CI
- attest the jar and deploy to SPT and GTNH (#34) ([`4c34ce3`](https://github.com/koreaeatsrice/patchee/commit/4c34ce3316cf0dd150d90c727d4d10f0060bad66))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.12.1...v1.13.0

## [1.12.1] - 2026-12-12

### Features
- add config-gated flint block compressor recipe (#30) ([`8da3e7a`](https://github.com/koreaeatsrice/patchee/commit/8da3e7a42f2247e745750a99d23e450216aa5d72))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.12.0...v1.12.1

## [1.12.0] - 2026-12-11

### Features
- add config-gated Primordial Pearl seed recipe (#29) ([`571f829`](https://github.com/koreaeatsrice/patchee/commit/571f829dd620aea4d41c04100a18bfa5950d396d))

### Bug Fixes
- **pickrank**: clear chat name cache, read local rank tags, and refresh v1.11 docs (#28) ([`65deb0e`](https://github.com/koreaeatsrice/patchee/commit/65deb0ea5b6521f167f7f630f1d1a530d9d7d710))
- **bogosorter**: remap renamed VendingMachine soloTeam field on class load ([`65be3f2`](https://github.com/koreaeatsrice/patchee/commit/65be3f279a7ff583f56da24f73c89bad67c94790))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.11.0...v1.12.0

## [1.11.0] - 2026-12-06

### Features
- self-service ServerUtilities rank tags (/pickrank) ([`63f0ea0`](https://github.com/koreaeatsrice/patchee/commit/63f0ea09ee9f443b8a1280890250fb3c097a66d0))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.10.5...v1.11.0

## [1.10.5] - 2026-12-01

### Bug Fixes
- **flight**: cancel planet gravity during hover flight and mute the Traveler boots boost ([`2cbf4cc`](https://github.com/koreaeatsrice/patchee/commit/2cbf4cc8fdf05a052fadeb55ab966704b64e1a96))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.10.4...v1.10.5

## [1.10.4] - 2026-11-30

### Bug Fixes
- **lightoverlay**: retarget the F7 patch to NEI 2.8.176's MobOverlayScan$Column (#23) ([`69919bb`](https://github.com/koreaeatsrice/patchee/commit/69919bb8a9dd3f575721988574872f292dd9aeee))
- **supertank**: clear the debuffs while an empty tank is carried (#22) ([`537e8ba`](https://github.com/koreaeatsrice/patchee/commit/537e8ba5b709e696ee10dcb7ab130f11ef237cff))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.10.3...v1.10.4

## [1.10.3] - 2026-11-30

### Bug Fixes
- **flight**: set the quantum hover to the 0.2875 midpoint (#21) ([`50ee7d5`](https://github.com/koreaeatsrice/patchee/commit/50ee7d5c65c9c4cdbedea8a000a46cda51c22acd))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.10.2...v1.10.3

## [1.10.2] - 2026-11-30

### Bug Fixes
- **fishtrap**: plain shift-click drains GT++'s fish trap; sorter hotkeys work (#17) ([`7341445`](https://github.com/koreaeatsrice/patchee/commit/73414452965cbfd755350c2d13f3f36c43dfe846))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.10.1...v1.10.2

## [1.10.1] - 2026-11-30

### Bug Fixes
- **pollution**: never touch FML Loader from the coremod phase (#18) ([`687548e`](https://github.com/koreaeatsrice/patchee/commit/687548e0b741d86dc0b65bd3cbde1203e0ee9c44))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.10.0...v1.10.1

## [1.10.0] - 2026-11-30

### Features
- **greenscreen**: make Lapis Caelestis hammer-harvestable (#14) ([`d06aa7b`](https://github.com/koreaeatsrice/patchee/commit/d06aa7bf199d52ac924b84c10e0363f944f25ce1))
- **flight**: quantum hovers at 0.4 a tick, advanced nano back to stock 0.2 (#13) ([`a5d8b63`](https://github.com/koreaeatsrice/patchee/commit/a5d8b637c454ceb1afd24e487c6545766507111d))

### Bug Fixes
- **greenscreen**: fail loud per meta, verify level, add self-test (#15) ([`93f3ca7`](https://github.com/koreaeatsrice/patchee/commit/93f3ca713f3fab9c172ed0da454619fd43b24c92))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.9.1...v1.10.0

## [1.9.1] - 2026-11-21

### Bug Fixes
- **supertank**: stop leaving a stuck debuff on clients without patchee (#11) ([`401c7d6`](https://github.com/koreaeatsrice/patchee/commit/401c7d671d605a13350ff89efac68f6b47fcc59e))

### Documentation & Wiki
- **supertank**: document the handshake-gated clear (#12) ([`0ba8084`](https://github.com/koreaeatsrice/patchee/commit/0ba8084f4b99ee21ea5cb067cc7e0ae4f5bc354c))
- add AGENTS.md and comprehensive contributor documentation (#10) ([`dcada65`](https://github.com/koreaeatsrice/patchee/commit/dcada65b25ae8c9e8beaf56617686660aafca24b))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.9.0...v1.9.1

## [1.9.0] - 2026-11-21

### Features
- **pollution**: always send real pollution, hide visuals on the client (#9) ([`9e5a789`](https://github.com/koreaeatsrice/patchee/commit/9e5a789a7190f3b230a28c70c3bc9806f24a4ed6))
- **pollution**: keep pollution on with no downsides and no smog ([`2e021db`](https://github.com/koreaeatsrice/patchee/commit/2e021db10a369c68caf13df13a707483f8d856a2))
- **pollution**: stop GregTech sending pollution values to clients ([`355148e`](https://github.com/koreaeatsrice/patchee/commit/355148e847150e37de90b1664c79dfba5cc9e6be))

### Bug Fixes
- **pollution**: ship the client packet rewrite off by default (#8) ([`9b13768`](https://github.com/koreaeatsrice/patchee/commit/9b13768bdb8d76d279d5694076b545d7f3f5b48f))

### Documentation & Wiki
- **readme**: one short sentence per feature bullet ([`7f84cfa`](https://github.com/koreaeatsrice/patchee/commit/7f84cfae9aeb97b20725651ab4d793d3cf3d6c94))

### Tests & Verification
- **fishtrap**: prove shift-click moves the clicked stack in and out of the Fish Trap (#1) ([`aab16ef`](https://github.com/koreaeatsrice/patchee/commit/aab16efc15e6e4f24ec4501472f4aaa05d528eba))

### Maintenance & CI
- **release**: v1.9.1 ([`4e3d6e6`](https://github.com/koreaeatsrice/patchee/commit/4e3d6e69306de07733fbc2762081f933f348eac7))
- **release**: v1.9.0 ([`66ee2aa`](https://github.com/koreaeatsrice/patchee/commit/66ee2aa94a84679db91b1e3607b30da6355a07cf))
- remove stale handover reports from review/ ([`d8230ba`](https://github.com/koreaeatsrice/patchee/commit/d8230ba1e1ee3eec65430068c0b198ba289a6706))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.8.1...v1.9.0

## [1.9.1] - 2026-11-21

### Bug Fixes
- **pollution**: ship the client packet rewrite off by default (#8) ([`9b13768`](https://github.com/koreaeatsrice/patchee/commit/9b13768bdb8d76d279d5694076b545d7f3f5b48f))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.9.0...v1.9.1

## [1.9.0] - 2026-11-21

### Features
- **pollution**: keep pollution on with no downsides and no smog ([`2e021db`](https://github.com/koreaeatsrice/patchee/commit/2e021db10a369c68caf13df13a707483f8d856a2))
- **pollution**: stop GregTech sending pollution values to clients ([`355148e`](https://github.com/koreaeatsrice/patchee/commit/355148e847150e37de90b1664c79dfba5cc9e6be))

### Documentation & Wiki
- **readme**: one short sentence per feature bullet ([`7f84cfa`](https://github.com/koreaeatsrice/patchee/commit/7f84cfae9aeb97b20725651ab4d793d3cf3d6c94))

### Tests & Verification
- **fishtrap**: prove shift-click moves the clicked stack in and out of the Fish Trap (#1) ([`aab16ef`](https://github.com/koreaeatsrice/patchee/commit/aab16efc15e6e4f24ec4501472f4aaa05d528eba))

### Maintenance & CI
- remove stale handover reports from review/ ([`d8230ba`](https://github.com/koreaeatsrice/patchee/commit/d8230ba1e1ee3eec65430068c0b198ba289a6706))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.8.1...v1.9.0

## [1.8.1] - 2026-11-16

### Bug Fixes
- **flight**: vertical hover speed now matches horizontal flight speed, up and down ([`1fdf27d`](https://github.com/koreaeatsrice/patchee/commit/1fdf27d8d54c2c207596c4cc5553d50e839882e0))
- **credits**: stop crediting the unrelated uriel GitHub account (#24) ([`0c07376`](https://github.com/koreaeatsrice/patchee/commit/0c073762f860111478a1331c24eb1c95eb32511c))

### Documentation & Wiki
- **readme**: keep every feature bullet to one sentence ([`5a30699`](https://github.com/koreaeatsrice/patchee/commit/5a30699b71f90a667f3c3b8656010a4349c27c1c))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.8.0...v1.8.1

## [1.8.0] - 2026-11-15

### Features
- **flight**: faster IC2 hover climb, hold altitude on sneak+jump, grounded guard ([`cce98af`](https://github.com/koreaeatsrice/patchee/commit/cce98af3ee5545913f9fa27b2badb00590262553))
- **tf**: floor wrapped aurora/castle blocks and cover the whole family (#21) ([`ccc5b19`](https://github.com/koreaeatsrice/patchee/commit/ccc5b193b7bc5d0ae8cd15e523dbe097f2e13a6e))
- **fishtrap**: make the Fish Trap sortable for BogoSorter ([`d4dc011`](https://github.com/koreaeatsrice/patchee/commit/d4dc0111797c71cd453f71af28192b062582907d))

### Bug Fixes
- **glassbreak**: stop Blood Arsenal cutting players on Chisel non-glass technical blocks (#23) ([`4f68cdf`](https://github.com/koreaeatsrice/patchee/commit/4f68cdfdbbc3e3f3c8f2cebe5b71fc3d77b3fd01))

### Documentation & Wiki
- **readme**: restore the AI disclaimer (#19) ([`8a67826`](https://github.com/koreaeatsrice/patchee/commit/8a6782678e2e204394d5abc0abf9520108e19707))
- **readme**: rebuild the front page (#18) ([`c4be489`](https://github.com/koreaeatsrice/patchee/commit/c4be4894bf4e638f82c46d80509ea87ccc03f609))
- **readme**: one sentence per feature (#17) ([`fdbc532`](https://github.com/koreaeatsrice/patchee/commit/fdbc5320c803b637cb3ccb25f6328146dae621fc))

### Other Changes
- Update README.md ([`67f1c92`](https://github.com/koreaeatsrice/patchee/commit/67f1c92a9fd6da3dee9b9c1b497d1f935bb1cd5f))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.7.3...v1.8.0

## [1.7.3] - 2026-11-01

### Bug Fixes
- **enrichedfertilizer**: drop GregTech's NEI recipe cache on the client (#16) ([`da2526b`](https://github.com/koreaeatsrice/patchee/commit/da2526b37f6bfade1c6ba2e5ddfdb6322306245a))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.7.2...v1.7.3

## [1.7.2] - 2026-11-01

### Features
- **tf**: match aurora break to the castle and add Weathered Deadrock (#15) ([`27ca7af`](https://github.com/koreaeatsrice/patchee/commit/27ca7af7437821fc38923d5d0c9bf422e77a4183))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.7.1...v1.7.2

## [1.7.1] - 2026-11-01

### Bug Fixes
- **enrichedfertilizer**: resolve the cropsnh fluids case-insensitively (#14) ([`689d77e`](https://github.com/koreaeatsrice/patchee/commit/689d77e50333a779f09452166bb3cea9d7f409ce))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.7.0...v1.7.1

## [1.7.0] - 2026-10-31

### Features
- **enrichedfertilizer**: keep the old enriched fertilizer recipe (#12) ([`ca6dc39`](https://github.com/koreaeatsrice/patchee/commit/ca6dc39cbf015289e23b5a86bf517bee795d025c))

### Bug Fixes
- **tf-breakspeed**: make the Twilight Forest break-speed floors actually apply (#13) ([`31769af`](https://github.com/koreaeatsrice/patchee/commit/31769af4233f060a039497bd0de332e02f32e59e))

### Documentation & Wiki
- **readme**: one short line per feature (#11) ([`f195b63`](https://github.com/koreaeatsrice/patchee/commit/f195b6350a76329fdb969d43533fc8b7b643cfbd))
- **readme**: drop the LLM disclaimer; one Twilight Forest entry (#10) ([`aabf131`](https://github.com/koreaeatsrice/patchee/commit/aabf1318d8ccefeefab09eabd3a7b1eb3ce3506f))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.6.1...v1.7.0

## [1.6.1] - 2026-10-19

### Bug Fixes
- **teamchunkcap**: read a team's limit from the best member's per-rank setting (#9) ([`f07c314`](https://github.com/koreaeatsrice/patchee/commit/f07c314f3014e1e459e9fad6480f47566952f89b))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.6.0...v1.6.1

## [1.6.0] - 2026-10-17

### Features
- **finalcastlebreak**: take the Final Castle apart once Glacier is earned (#8) ([`e087920`](https://github.com/koreaeatsrice/patchee/commit/e0879205c81f96c1d9f97773877ff80e304bed1e))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.5.1...v1.6.0

## [1.5.1] - 2026-10-15

### Bug Fixes
- **teamchunkcap**: write claim-clamp samples to logs/patchee-claims.log instead of the console (#7) ([`9605420`](https://github.com/koreaeatsrice/patchee/commit/96054204ab409da4378c02d5202976199b79957a))

### Other Changes
- Refactor README.md for clarity on features ([`81e8c6d`](https://github.com/koreaeatsrice/patchee/commit/81e8c6df4abcd6f8309af7d2ea09631741a86a56))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.5.0...v1.5.1

## [1.5.0] - 2026-10-14

### Features
- **teamchunkcap**: cap a team's chunk claims at 1500 and chunk loads at 500 (#6) ([`3c4338d`](https://github.com/koreaeatsrice/patchee/commit/3c4338d0fa391f1c0d9993e07352c169b15dce1f))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.4.0...v1.5.0

## [1.4.0] - 2026-10-12

### Features
- backport modern Twilight Forest break speeds (aurora blocks and arctic fur) ([`8ebb561`](https://github.com/koreaeatsrice/patchee/commit/8ebb561a23c603ace5a413ba80d443d6f4d52b51))

### Documentation & Wiki
- rewrite the README in the project's own voice (#4) ([`2cc6cbb`](https://github.com/koreaeatsrice/patchee/commit/2cc6cbb8aa3c205b29c87ed32dbf494594255955))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.3.1...v1.4.0

## [1.3.1] - 2026-10-02

### Bug Fixes
- **lightoverlay**: apply NEI's light patch at class load instead of a Mixin (#3) ([`8954534`](https://github.com/koreaeatsrice/patchee/commit/895453440df09050ce5eaee43f3b1e01f300834f))
- **release**: @-mention contributors and always credit the owner ([`31859d4`](https://github.com/koreaeatsrice/patchee/commit/31859d4c9934afe68d83d661a469f807fdae7050))
- **changelog**: de-duplicate the v1.3.0 section (one section per version) ([`a1b5ad1`](https://github.com/koreaeatsrice/patchee/commit/a1b5ad1cb8cddf9466eb0e5a40fe0c004effc076))

### Maintenance & CI
- run the release-engine unit tests on every push and PR (#2) ([`eeb0b0b`](https://github.com/koreaeatsrice/patchee/commit/eeb0b0b68acb40c75292c572bf797d3ec57e1b22))

### Other Changes
- Update README for clarity on GTNH server add-on ([`9833676`](https://github.com/koreaeatsrice/patchee/commit/9833676ba87fadafc9e281bbdcb016aaa689bc89))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.3.0...v1.3.1

## [1.3.0] - 2026-10-02

### Features
- **lightoverlay**: per-dimension F7 overlay light threshold (client mixin) ([`58adbdf`](https://github.com/koreaeatsrice/patchee/commit/58adbdf4e89fc915259806b31302c3fc2a611c83))

### Bug Fixes
- **build**: normalize gradlew.bat line endings so checkouts stop reporting dirty ([`1b1e2f1`](https://github.com/koreaeatsrice/patchee/commit/1b1e2f1c4692ada7eeebf5862b2a22870fefeca1))
- **security**: remaining review findings (automerge gate, wrapper checksum) + SECURITY-REVIEW update ([`31f473c`](https://github.com/koreaeatsrice/patchee/commit/31f473cc35fa6c55dfb410ebcc4c143a0a9bc6e1))
- **security**: release-workflow command injection + fail-soft event handlers (review findings) ([`ff3e38d`](https://github.com/koreaeatsrice/patchee/commit/ff3e38d609b0c37f70cd922ce9e509f43a650921))
- **changelog**: restore the v1.2.0 section (the previous publish snapshot reverted it) ([`1146f33`](https://github.com/koreaeatsrice/patchee/commit/1146f337a7289966550f2cbbcaceb7ee13409e16))

### Documentation & Wiki
- finish the SECURITY-REVIEW.md sync ([`4309e55`](https://github.com/koreaeatsrice/patchee/commit/4309e5590750f117977b5a3916a8962bcfcaface))
- add SECURITY-REVIEW.md (dependabot triage + CodeQL result) ([`25cd2fe`](https://github.com/koreaeatsrice/patchee/commit/25cd2fec6504e31025cdcb08d8d974690b021209))
- correct the client-side claims — join-optional, out of step without it ([`dc33158`](https://github.com/koreaeatsrice/patchee/commit/dc331581ec139fe62b60eef09025415a09665a2b))
- **readme**: neutral rewrite — Warning/Note disclaimer split, plain wording throughout ([`87b21f9`](https://github.com/koreaeatsrice/patchee/commit/87b21f90378885ce30c77afd0dbdb40927c00adb))

### Maintenance & CI
- **release**: v1.3.0 ([`78bd693`](https://github.com/koreaeatsrice/patchee/commit/78bd6930ccfc4932c5e07fef34192c4ae004d990))
- bump the GTNH convention toolchain 2.0.20 -> 2.0.33 (adopt upstream) ([`ea0ab7e`](https://github.com/koreaeatsrice/patchee/commit/ea0ab7e0c2c0c0dc245d5c449ad253c02be132ea))

### Other Changes
- Update README with project details and emphasis ([`d6396a9`](https://github.com/koreaeatsrice/patchee/commit/d6396a9f313f337b596d46b8dd11897497a9d766))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.2.0...v1.3.0

## [1.2.0] - 2026-09-30

### Features
- **veinconfig**: server-enforced VeinMiner limits (sand/clay/gravel, cap 64, radius 20) + docs + CI smoke coverage ([`c59ba94`](https://github.com/koreaeatsrice/patchee/commit/c59ba944745683c0edbb5f42dd14eb157e946614))

### Bug Fixes
- **build**: store gradlew.bat normalised (clean checkouts; no more '-dirty' version strings) ([`4579846`](https://github.com/koreaeatsrice/patchee/commit/457984676d2bef76022adfe4fafb71ab69c668c4))

### Maintenance & CI
- **changelog**: remove the stale v1.2.0 section ahead of the clean re-cut ([`3d40556`](https://github.com/koreaeatsrice/patchee/commit/3d405567072ba5f8a2ac9fef6cf297a37522df83))
- **release**: v1.2.0 ([`f1d4228`](https://github.com/koreaeatsrice/patchee/commit/f1d4228a2b5976cd7b406c07ab673127be085eec))

### Contributors

- @koreaeatsrice

**Full changelog**: https://github.com/koreaeatsrice/patchee/compare/v1.1.0...v1.2.0
