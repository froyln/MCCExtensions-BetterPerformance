# How BetterPerformance works

| Workload | Optimization |
| --- | --- |
| Light reads and writes | Look up a loaded chunk once instead of checking the chunk map and looking it up again. |
| Lighting, chunk checks, redstone dust, torches, pistons and fire | Reuse private direction arrays in read-only loops. |
| Repeaters, comparators, buttons and levers | Reuse direction arrays for support checks and neighbor updates. |
| Water, lava, sponges, frosted ice and concrete powder | Reuse direction arrays during neighboring block checks. |
| Swimming pathfinding, shulkers and Nether glowstone generation | Reuse direction arrays without changing traversal order or random calls. |
| Entity movement | Test full cubes against the query bounds before constructing a translated collision box. Partial blocks and custom query box types keep their original checks. |
| Chunk section palettes | Reserve two extra entries in the initial hash map capacity to avoid rebuilding the table just before the palette grows. This uses slightly more memory for sparsely filled hash palettes. |
| Mob spawning | Reuse the list of creature types in its original order. |
| Living entities | Reuse equipment slot arrays for ticking, saving, equipment checks and initial equipment updates to tracking players. |
| Hoppers | Scan fixed inventory slots by index for empty and full checks, keeping the original item tests and early returns. |

The adapter patches classes in memory. Each enum cache fills on first use after activation. If an expected patch count differs on another build, the adapter skips that class and logs a warning.

## Vanilla behavior

BetterPerformance leaves chunk loads, neighbor updates, lighting propagation, piston movement, transfer cooldowns, spawn attempts and random calls in place. It never writes Carpet rules. Existing non-vanilla settings remain active. For vanilla behavior, check that `redstoneDustAlgorithm` is `vanilla` and that `newLight`, `optimizedTileEntities`, `optimizedTileEntityRemoval` and `optimizedDespawnRange` are all `false`.

The light optimization runs only in the standard server world classes. It asks the server provider for an already loaded chunk, preserving the provider’s cancellation of pending unloads. If no chunk is available, the original code handles the request. The optimization never caches a chunk or light value across calls. Height checks, the light propagation queue and change notifications stay in place.

Allocation savings depend on workload and JVM optimizations. Compare tick times and garbage collection under the same load before and after installation.

## Flashing-lamp benchmark

The single-lookup change reduced mean tick time in all four comparisons against BetterPerformance `b4c6197`. Both builds had the extension enabled. This test isolates the change from earlier optimizations.

| Metric | Previous build | Single lookup | Reduction |
|---|---:|---:|---:|
| Mean milliseconds per tick | 12.236 | 10.845 | 11.4% |
| 95th percentile milliseconds per tick | 113.37 | 96.40 | 15.0% |
| Server thread CPU milliseconds per tick | 12.013 | 10.579 | 11.9% |

Each value is the median of four fresh Java 8 server runs. The order alternated within pairs. One simulated player kept the test area active while a 32-block power strip switched every eight ticks. The circuit included 16 lamps spanning a chunk boundary and eight pistons. Each run measured 768 accelerated ticks after warmup and verified the powered and unpowered states.

The new build still had 91–97 ticks above 50 ms per run. Server thread allocations rose 0.7% in this workload. These results describe the test circuit on a shared Ryzen 5 2600 with a 1 GiB heap. They do not predict multiplayer TPS.

## Verification

Run the following from the patched MCCExtensions checkout. Set `KISDE_JAR` to the absolute path of your unmodified Kisde-Carpet 1.12.2 end-portal-fix JAR. The child server runs with the Gradle Java 8 toolchain.

```sh
./gradlew -PkisdeJar="${KISDE_JAR:?Set KISDE_JAR first}" :mccextensions-adapter-kisde-1.12.2:test :integration-tests:test --tests '*betterPerformance*'
```

An explicit missing file fails verification. Without the property, Gradle looks for `../Kisde-carpet/build/distributions/Kisde-Carpet-1.12.2-end-portal-fix.jar`. Server-dependent tests skip when that default is absent.

The adapter tests verify all transformed classes with ASM. They check collision boundaries, palette promotion and fallback on incompatible bytecode. The live test checks default rules, transfers an item from the last hopper slot and powers dust beside an unloaded chunk. The neighboring chunk must load and its piston must extend. A sealed chamber then checks light across the chunk boundary. After glowstone placement, the neighboring cell must read 14 and the cell above it 13. Both must return to zero after removal.

The collision and palette work draws on [Lithium’s optimization categories](https://github.com/CaffeineMC/lithium/wiki/Configuration-File/8aa578362757acb68e3ad8662889b8bab47a5b28). BetterPerformance uses Minecraft 1.12.2’s own intersection and palette methods and requires no additional mod.
