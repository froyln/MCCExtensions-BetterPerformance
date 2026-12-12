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
        ClassWriter writer = new ClassWriter(0);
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
}
