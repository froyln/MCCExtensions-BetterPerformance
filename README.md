<div align="center">

# BetterPerformance

**Reduce temporary allocations on Kisde-Carpet 1.12.2 while keeping the server’s existing gameplay rules.**

![Java 8](https://img.shields.io/badge/Java-8-blue)
[![MIT](https://img.shields.io/badge/license-MIT-green)](LICENSE)

[Optimization details and tests](docs/README.md) · [MCCExtensions](https://github.com/froyln/MCCExtensions)

</div>

---

BetterPerformance reduces allocations in collision checks, chunk palettes, hopper scans, lighting, redstone and entity updates. It leaves vanilla chunk loading and update order in place. It does not change Carpet rules or edit the server JAR.

## Benchmarks

BetterPerformance reduced mean tick time in all four paired trials with hoppers and pigs. With hoppers alone, the server thread allocated **67.5% fewer bytes per tick**.

| Workload | Off (ms/tick) | On (ms/tick) | Tick time reduction | Fewer bytes allocated per tick |
|---|---:|---:|---:|---:|
| One simulated player | 0.821 | 0.809 | 1.4% | 1.5% |
| 2,048 hoppers under empty droppers | 0.788 | 0.629 | 20.2% | 67.5% |
| Hoppers and 192 pigs with AI disabled | 1.427 | 0.966 | 32.3% | 53.6% |
| Hoppers, pigs, redstone, 16 pistons and 16 lamps | 15.017 | 14.170 | 5.6% | 40.0% |

**Tick spikes persisted with flashing lamps.** The mixed workload switched power every eight ticks. With BetterPerformance enabled, the 95th percentile reached 121.3 ms, above the 50 ms budget for 20 TPS. In one additional pair with stone replacing the lamps, neither run exceeded 50 ms across 2,000 measured ticks. This comparison includes all lamp updates and cannot isolate lighting costs.

**Method.** Each column reports the median of four trial means. Percentages use unrounded values. All eight main trials and two lamp controls ran 9,500 accelerated ticks each in fresh flat worlds. Measurements exclude setup and warmup. Both configurations used the same patched launcher on Kisde-Carpet 1.12.2, OpenJDK 8u514, a 1 GiB heap and a shared Ryzen 5 2600.

The mixed workload ran slower with BetterPerformance in one of four pairs. Natural spawning was disabled. These tests do not predict multiplayer TPS or measure mob AI.

## Build

The extension requires the `server.allocationOptimizations` capability. The included [patch](support/mccextensions.patch) connects the API and adapter sources under `support/` to a pinned MCCExtensions checkout. Use a fresh directory and keep both repositories side by side with the names shown. Install a JDK for Gradle 8.14 and a Java 8 JDK for the build toolchain.

```sh
git clone https://github.com/froyln/MCCExtensions-BetterPerformance.git
git clone https://github.com/froyln/MCCExtensions.git
cd MCCExtensions
git checkout --detach 45897181ae8a8b5edd3eaeff70f115078197ebe5
git apply ../MCCExtensions-BetterPerformance/support/mccextensions.patch
./gradlew :BetterPerformance:jar :mccextensions-launcher:shadowJar
```

## Install

1. Stop the server. Remove `performance-1.0.0.jar` if you installed the earlier extension.
2. Use `MCCExtensions/mccextensions-launcher/build/libs/mccextensions.jar` as the [launcher](https://github.com/froyln/MCCExtensions/blob/45897181ae8a8b5edd3eaeff70f115078197ebe5/docs/operator/getting-started.md). The launcher contains the required adapter.
3. Copy `MCCExtensions-BetterPerformance/build/libs/BetterPerformance-1.0.0.jar` into `mccextensions/extensions/`.
4. Start the server. Check the console for `BetterPerformance enabled allocation optimizations`.

To disable the optimizations, remove the extension JAR and restart. Existing non-vanilla Carpet settings remain active.
