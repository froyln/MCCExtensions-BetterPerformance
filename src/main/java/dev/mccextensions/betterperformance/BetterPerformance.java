package dev.mccextensions.betterperformance;

import dev.mccextensions.api.Extension;
import dev.mccextensions.api.ExtensionContext;
import dev.mccextensions.api.ServerContext;
import dev.mccextensions.api.capability.OptimizationCapability;

public final class BetterPerformance implements Extension {
    private ExtensionContext context;
    private OptimizationCapability optimizations;

    @Override
    public void onInitialize(ExtensionContext context) {
        optimizations = context.capabilities().get(OptimizationCapability.class)
                .orElseThrow(() -> new IllegalStateException("Missing server.allocationOptimizations"));
        this.context = context;
    }

    @Override
    public void onServerLoaded(ServerContext server) {
        optimizations.enableAllocationOptimizations();
        context.logger().info("BetterPerformance enabled allocation optimizations");
    }
}
