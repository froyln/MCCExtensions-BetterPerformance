<div align="center">

# BetterPerformance

**Reduce temporary allocations on Kisde-Carpet 1.12.2 while keeping the server’s existing gameplay rules.**

![Java 8](https://img.shields.io/badge/Java-8-blue)
[![MIT](https://img.shields.io/badge/license-MIT-green)](LICENSE)

[Optimization details and tests](docs/README.md) · [MCCExtensions](https://github.com/froyln/MCCExtensions)

</div>

---

BetterPerformance reduces allocations in collision checks, chunk palettes, hopper scans, lighting, redstone and entity updates. It leaves vanilla chunk loading and update order in place. It does not change Carpet rules or edit the server JAR.

## Commands

Use the server console or an account with operator level 2 or higher. Run `/BetterPerformance` to see the master switch and configured groups. Tab completion lists the options. The lowercase command also works.

```text
/BetterPerformance enable false
/BetterPerformance LightOptimization false
/BetterPerformance enable true
```

This pauses every optimization, deselects lighting, then resumes with lighting off. The command stays available while paused. Use `/BetterPerformance all false` to clear every selection or `/BetterPerformance all true` to select every group. Neither changes the master switch. All settings reset to enabled on restart.

Use `/BetterPerformance <option> true` or `/BetterPerformance <option> false` for each group.

| Option | Affected code |
| --- | --- |
| `LightOptimization` | World and chunk lighting loops |
| `HopperOptimization` | Empty and full inventory checks |
| `RedstoneOptimization` | Neighbor power checks, dust, torches, diodes, buttons and levers |
| `PistonOptimization` | Piston base direction loops |
| `MobSpawningOptimization` | Creature type iteration |
| `EquipmentOptimization` | Entity equipment and tracking loops |
| `CollisionOptimization` | Full block collision checks |
| `PaletteOptimization` | Initial capacity of newly created chunk palettes |
| `FluidOptimization` | Flowing and stationary liquid loops |
| `BlockOptimization` | Fire, sponge, frosted ice and concrete powder loops |
| `PathfindingOptimization` | Swimming pathfinding |
| `WorldGenerationOptimization` | Glowstone generation |

Disabling a group bypasses its optimized paths on subsequent calls. Existing palettes retain their capacity. These controls leave the underlying game mechanics enabled.

## Benchmarks

The table below predates the single-lookup lighting change. The [flashing-lamp benchmark](docs/README.md#flashing-lamp-benchmark) compares that change against the previous build.

**TPS** measures ticks per second. Higher is faster. **MSPT** measures milliseconds per tick. Lower is faster.

These tests used Carpet tick warp to remove the normal **20 TPS** cap. The TPS columns show uncapped throughput. A server running at normal speed has 50 ms to finish each tick.

| Workload | TPS off | TPS on | TPS gain | MSPT off | MSPT on | MSPT reduction |
|---|---:|---:|---:|---:|---:|---:|
| One simulated player | 1,218.2 | 1,235.7 | **+1.4%** | 0.821 | 0.809 | **1.4%** |
| 2,048 hoppers under empty droppers | 1,269.5 | 1,590.4 | **+25.3%** | 0.788 | 0.629 | **20.2%** |
| Hoppers and 192 pigs with AI disabled | 700.9 | 1,035.6 | **+47.8%** | 1.427 | 0.966 | **32.3%** |
| Hoppers, pigs, redstone, 16 pistons and 16 lamps | 66.6 | 70.6 | **+6.0%** | 15.017 | 14.170 | **5.6%** |

With 2,048 hoppers, BetterPerformance used **20.2% less time per tick**. That let the server process **25.3% more ticks per second** during tick warp.

**Flashing lamps still caused lag spikes.** The mixed workload switched power every eight ticks. With BetterPerformance enabled, the 95th percentile reached 121.3 MSPT. In two extra runs with stone replacing the lamps, neither run exceeded 50 MSPT across 2,000 measured ticks.

**Method.** Off and on refer to BetterPerformance. MSPT is the median of four run averages per condition. TPS is 1,000 divided by the unrounded MSPT. Both percentages use the unrounded results with BetterPerformance off as the baseline. Each run used a fresh flat world and 9,500 accelerated ticks. Measurements exclude setup and warmup.

Both configurations used the same patched launcher on Kisde-Carpet 1.12.2, OpenJDK 8u514, a 1 GiB heap and a shared Ryzen 5 2600. The mixed workload ran slower with BetterPerformance in one of four pairs. Natural spawning and pig AI were disabled. Multiplayer TPS was not measured.

## Build

Use a JDK compatible with Gradle 8.14 and a Java 8 JDK for compilation. Build against the current MCCExtensions API with both checkouts side by side.

```sh
git clone https://github.com/froyln/MCCExtensions-BetterPerformance.git
git clone https://github.com/froyln/MCCExtensions.git
git clone https://github.com/froyln/MCCExtensions-Adapter-Kisde-Carpet.git
cd MCCExtensions
./gradlew :mccextensions-api:publishToMavenLocal :mccextensions-testkit:publishToMavenLocal :mccextensions-launcher:shadowJar :mccextensions-agent:shadowJar
./gradlew -p ../MCCExtensions-Adapter-Kisde-Carpet shadowJar
./gradlew -p ../MCCExtensions-BetterPerformance build
```

The benchmarks above used the [legacy pinned build](https://github.com/froyln/MCCExtensions-BetterPerformance/tree/5f038e3#build). The files in `support/` apply only to that build.

## Install

1. Stop the server. Remove `performance-1.0.0.jar` if you installed the earlier extension.
2. Follow the [launcher setup guide](https://github.com/froyln/MCCExtensions/blob/main/docs/operator/getting-started.md). Update the launcher and install the matching `*-all.jar` adapter that provides `server.optimizationControls` in `mccextensions/adapters/`. See the [Kisde adapter](https://github.com/froyln/MCCExtensions-Adapter-Kisde-Carpet).
3. Copy `MCCExtensions-BetterPerformance/build/libs/BetterPerformance-1.0.0.jar` into `mccextensions/extensions/`.
4. Start the server. Check the console for `BetterPerformance enabled allocation optimizations`.

To uninstall, remove the extension JAR and restart. Existing non-vanilla Carpet settings remain active.
