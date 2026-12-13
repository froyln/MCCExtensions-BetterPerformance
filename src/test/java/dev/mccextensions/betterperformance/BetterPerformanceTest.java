package dev.mccextensions.betterperformance;

import dev.mccextensions.api.ExtensionMetadata;
import dev.mccextensions.api.capability.OptimizationCapability;
import dev.mccextensions.testkit.MockServerHarness;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.InputStream;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public class BetterPerformanceTest {
    private static final String NAME = "server.allocationOptimizations";
    @Rule public TemporaryFolder root = new TemporaryFolder();

    private ExtensionMetadata metadata() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream("/mccextension.json")) {
            return ExtensionMetadata.parse(stream);
        }
    }

    @Test
    public void missingServiceRollsBackAndAllowsRetry() throws Exception {
        MockServerHarness harness = new MockServerHarness(root.getRoot().toPath());
        harness.registerCapability(NAME, Object.class, new Object());
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> harness.loadExtension(new BetterPerformance(), metadata()));
        assertTrue(error.getMessage().contains(NAME));
        harness.registerCapability(NAME, OptimizationCapability.class, () -> {});
        assertTrue(harness.loadExtension(new BetterPerformance(), metadata()));
    }

    @Test
    public void enablesOnceAtServerLoad() throws Exception {
        MockServerHarness harness = new MockServerHarness(root.getRoot().toPath());
        AtomicInteger calls = new AtomicInteger();
        harness.registerCapability(NAME, OptimizationCapability.class, calls::incrementAndGet);
        BetterPerformance extension = new BetterPerformance();
        harness.loadExtension(extension, metadata());
        assertEquals(1, calls.get());
    }
}
