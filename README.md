<div align="center">

# BetterPerformance

**Reduce temporary allocations on Kisde-Carpet 1.12.2 while keeping the server’s existing gameplay rules.**

![Java 8](https://img.shields.io/badge/Java-8-blue)
[![MIT](https://img.shields.io/badge/license-MIT-green)](LICENSE)

[Optimization details and tests](docs/README.md) · [MCCExtensions](https://github.com/froyln/MCCExtensions)

</div>

---

BetterPerformance reduces allocations in collision checks, chunk palettes, hopper scans, lighting, redstone and entity updates. It leaves vanilla chunk loading and update order in place. It does not change Carpet rules or edit the server JAR.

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
