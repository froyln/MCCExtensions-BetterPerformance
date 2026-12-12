package dev.mccextensions.adapter.kisde1122;

import dev.mccextensions.adapter.kisde1122.patches.AllocationPatch;
import dev.mccextensions.api.adapter.PatchContext;
import org.junit.Assume;
import org.junit.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.*;

import java.nio.file.Files;
import java.util.zip.ZipFile;

import static dev.mccextensions.adapter.kisde1122.NotchMappings1122.*;
import static org.junit.Assert.*;
import static org.objectweb.asm.Opcodes.*;

public class AllocationPatchTest {
    private static ClassNode read(String target) throws Exception {
        Assume.assumeTrue(Files.isRegularFile(Kisde1122AdapterTest.referenceJar()));
        try (ZipFile jar = new ZipFile(Kisde1122AdapterTest.referenceJar().toFile())) {
            ClassNode node = new ClassNode();
            new ClassReader(jar.getInputStream(jar.getEntry(target + ".class"))).accept(node, 0);
            return node;
        }
    }

    private static void assertSkipped(ClassNode node, String enumType, int sites) {
        ClassWriter writer = new JarInspectingClassWriter(ClassWriter.COMPUTE_FRAMES, Kisde1122AdapterTest.referenceJar(), AllocationPatchTest.class.getClassLoader());
        node.accept(writer);
        AllocationPatch patch = new AllocationPatch(Kisde1122AdapterTest.referenceJar(), node.name, enumType, sites);
        assertNull(patch.transform(writer.toByteArray(), AllocationPatchTest.class.getClassLoader(), new PatchContext() {
            public void recordHookHit(String id) { org.junit.Assert.fail(id); }
            public void fail(String id, String message) { org.junit.Assert.fail(message); }
            public boolean verifyBytecode() { return true; }
        }));
    }

    @Test
    public void skipsExistingCacheField() throws Exception {
        ClassNode world = read(WORLD);
        world.fields.add(new FieldNode(ACC_PRIVATE | ACC_STATIC, "mccextensions$loopValues", "[L" + FACING + ";", null, null));
        assertSkipped(world, FACING, 3);
    }

    @Test
    public void skipsHopperWithReorderedLocals() throws Exception {
        ClassNode hopper = read(TILE_ENTITY_HOPPER);
        for (MethodNode method : hopper.methods) {
            if (!"p".equals(method.name) || !"()Z".equals(method.desc)) continue;
            for (AbstractInsnNode node : method.instructions) {
                if (node instanceof VarInsnNode) {
                    VarInsnNode local = (VarInsnNode) node;
                    if (local.var == 1 || local.var == 2) local.var = 3 - local.var;
                }
            }
        }
        assertSkipped(hopper, null, 2);
    }

    @Test
    public void skipsCollisionHelperWithSwappedBoxes() throws Exception {
        ClassNode block = read(BLOCK);
        for (MethodNode method : block.methods) {
            if (!"(Let;Lbhb;Ljava/util/List;Lbhb;)V".equals(method.desc)) continue;
            for (AbstractInsnNode node : method.instructions) {
                if (node.getOpcode() != ALOAD) continue;
                VarInsnNode local = (VarInsnNode) node;
                if (local.var == 1 || local.var == 3) local.var = 4 - local.var;
            }
        }
        assertSkipped(block, null, 1);
    }

    private enum Direction { NORTH, SOUTH }

    private static class ConditionalArray {
        static Direction[] values(boolean clear) {
            Direction[] result = Direction.values();
            int last = result.length - 1;
            Direction value = result[last];
            if (clear && value == Direction.SOUTH) result = null;
            return result;
        }
    }

    @Test
    public void skipsArrayThatEscapesPastConditionalStore() throws Exception {
        ClassNode node = new ClassNode();
        String resource = "/" + org.objectweb.asm.Type.getInternalName(ConditionalArray.class) + ".class";
        try (java.io.InputStream in = getClass().getResourceAsStream(resource)) {
            new ClassReader(in).accept(node, 0);
        }
        assertSkipped(node, org.objectweb.asm.Type.getInternalName(Direction.class), 1);
    }

    @Test
    public void skipsWorldWithCustomLightLookup() throws Exception {
        ClassNode world = read(WORLD);
        for (MethodNode method : world.methods) {
            if (!"b".equals(method.name) || !"(Lana;Let;)I".equals(method.desc)) continue;
            for (AbstractInsnNode node : method.instructions) {
                if (!(node instanceof MethodInsnNode)) continue;
                MethodInsnNode call = (MethodInsnNode) node;
                if ("e".equals(call.name) && "(Let;)Z".equals(call.desc)) call.name = "h";
            }
        }
        assertSkipped(world, FACING, 3);
    }
}
