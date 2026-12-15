package dev.mccextensions.betterperformance;

import dev.mccextensions.api.ExtensionMetadata;
import dev.mccextensions.api.capability.OptimizationControls;
import dev.mccextensions.testkit.MockServerHarness;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.InputStream;
import dev.mccextensions.api.capability.OptimizationControls.Group;
import dev.mccextensions.testkit.TestCommandSender;
import java.util.EnumSet;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public class BetterPerformanceTest {
    private static final String NAME = "server.optimizationControls";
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
        harness.registerCapability(NAME, OptimizationControls.class, groups -> {});
        assertTrue(harness.loadExtension(new BetterPerformance(), metadata()));
    }

    @Test
    public void enablesOnceAtServerLoad() throws Exception {
        MockServerHarness harness = new MockServerHarness(root.getRoot().toPath());
        AtomicInteger calls = new AtomicInteger();
        harness.registerCapability(NAME, OptimizationControls.class, groups -> calls.incrementAndGet());
        BetterPerformance extension = new BetterPerformance();
        harness.loadExtension(extension, metadata());
        assertEquals(1, calls.get());
    }

    @Test
    public void masterPreservesSelectionsAndShutdownDisablesEverything() throws Exception {
        MockServerHarness harness = new MockServerHarness(root.getRoot().toPath());
        EnumSet<Group> active = EnumSet.noneOf(Group.class);
        harness.registerCapability(NAME, OptimizationControls.class, groups -> {
            active.clear();
            active.addAll(groups);
        });
        BetterPerformance extension = new BetterPerformance();
        harness.loadExtension(extension, metadata());
        TestCommandSender op = TestCommandSender.player("Admin", 2);
        assertEquals(EnumSet.allOf(Group.class), active);
        assertThrows(SecurityException.class, () -> harness.executeCommand(
                TestCommandSender.player("Guest", 0), "/BetterPerformance enable false"));
        harness.executeCommand(op, "/BetterPerformance enable typo");
        assertEquals(EnumSet.allOf(Group.class), active);
        harness.executeCommand(op, "/BetterPerformance LightOptimization false");
        assertEquals(EnumSet.complementOf(EnumSet.of(Group.LIGHT)), active);
        harness.executeCommand(op, "/BetterPerformance enable false");
        harness.executeCommand(op, "/betterperformance HopperOptimization false");
        assertTrue(active.isEmpty());
        harness.executeCommand(op, "/BetterPerformance enable true");
        assertEquals(EnumSet.complementOf(EnumSet.of(Group.LIGHT, Group.HOPPER)), active);
        harness.executeCommand(op, "/BetterPerformance all false");
        assertTrue(active.isEmpty());
        harness.executeCommand(op, "/BetterPerformance LightOptimization true");
        assertEquals(EnumSet.of(Group.LIGHT), active);
        harness.executeCommand(op, "/BetterPerformance all true");
        assertEquals(EnumSet.allOf(Group.class), active);
        assertTrue(harness.completeCommand(op, "BetterPerformance", "li").contains("LightOptimization"));
        harness.shutdownExtension(extension);
        assertTrue(active.isEmpty());
        assertFalse(harness.hasCommand("BetterPerformance"));
    }
}
