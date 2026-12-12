package dev.mccextensions.adapter.kisde1122.patches;

import dev.mccextensions.adapter.kisde1122.JarInspectingClassWriter;
import dev.mccextensions.adapter.kisde1122.Kisde1122Adapter;
import dev.mccextensions.api.adapter.ClassPatch;
import dev.mccextensions.api.adapter.PatchContext;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

import java.nio.file.Path;
import java.util.Collections;
import java.util.List;

import static dev.mccextensions.adapter.kisde1122.NotchMappings1122.*;
import static org.objectweb.asm.Opcodes.*;

public final class AllocationPatch implements ClassPatch {
    private static final String CACHE = "mccextensions$loopValues";
    private final Path jar;
    private final String target;
    private final String enumType;
    private final int expected;

    public AllocationPatch(Path jar, String target, String enumType, int expected) {
        this.jar = jar;
        this.target = target;
        this.enumType = enumType;
        this.expected = expected;
    }

    @Override public String targetInternalName() { return target; }
    @Override public boolean required() { return false; }
    @Override public List<String> expectedHookIds() { return Collections.singletonList("allocation." + target); }

    @Override
    public byte[] transform(byte[] bytes, ClassLoader loader, PatchContext context) {
        ClassReader reader = new ClassReader(bytes);
        ClassNode owner = new ClassNode();
        reader.accept(owner, 0);
        int matches = 0;
        if (enumType != null) {
            for (FieldNode field : owner.fields) {
                if (CACHE.equals(field.name)) return null;
            }
            String array = "[L" + enumType + ";";
            owner.fields.add(new FieldNode(ACC_PRIVATE | ACC_STATIC | ACC_VOLATILE | ACC_SYNTHETIC,
                    CACHE, array, null, null));
            for (MethodNode method : owner.methods) {
                Frame<SourceValue>[] frames = null;
                AbstractInsnNode[] instructions = method.instructions.toArray();
                for (AbstractInsnNode node : instructions) {
                    if (node.getOpcode() != INVOKESTATIC) continue;
                    MethodInsnNode call = (MethodInsnNode) node;
                    if (!enumType.equals(call.owner) || !"values".equals(call.name)
                            || !("()" + array).equals(call.desc)) continue;
                    if (frames == null) {
                        try {
                            frames = new Analyzer<>(new SourceInterpreter()).analyze(target, method);
                        } catch (AnalyzerException incompatible) {
                            break;
                        }
                    }
                    if (readOnlyLoop(call, instructions, frames)) {
                        cacheValues(method.instructions, call, array);
                        matches++;
                    }
                }
            }
        } else {
            for (MethodNode method : owner.methods) {
                if (target.equals(BLOCK) && skipFullBlockMisses(method)) matches++;
                if (target.equals(HASH_PALETTE) && reservePaletteSpace(method)) matches++;
                if (target.equals(TILE_ENTITY_HOPPER) && ("p".equals(method.name) || "r".equals(method.name)) && "()Z".equals(method.desc)
                        && indexHopperSlots(method)) matches++;
            }
        }
        if (matches != expected) {
            System.err.println("[MCCExtensions] Skipping allocation optimization for " + target
                    + " (expected " + expected + " sites, found " + matches + ")");
            return null;
        }
        if (WORLD.equals(target)) {
            int lightSites = 0;
            for (MethodNode method : owner.methods) {
                boolean read = "b".equals(method.name) && "(Lana;Let;)I".equals(method.desc);
                boolean write = "a".equals(method.name) && "(Lana;Let;I)V".equals(method.desc);
                if ((read || write) && useLoadedChunk(method, read)) lightSites++;
            }
            if (lightSites != 2 || owner.fields.stream().noneMatch(field ->
                    "v".equals(field.name) && "Laxr;".equals(field.desc) && (field.access & ACC_STATIC) == 0)) {
                System.err.println("[MCCExtensions] Skipping allocation optimization for incompatible world lighting");
                return null;
            }
        }
        ClassWriter writer = new JarInspectingClassWriter(reader, ClassWriter.COMPUTE_FRAMES, jar, loader);
        owner.accept(writer);
        context.recordHookHit(expectedHookIds().get(0));
        return writer.toByteArray();
    }

    // Keep the original height checks, missing-chunk defaults and light notifications.
    private static boolean useLoadedChunk(MethodNode method, boolean read) {
        for (AbstractInsnNode first : method.instructions) {
            if (!local(first, ALOAD, 0) || !local(next(first), ALOAD, 2)) continue;
            AbstractInsnNode check = next(next(first));
            if (!worldCall(check, "e", "(Let;)Z")) continue;
            AbstractInsnNode branch = next(check);
            if (branch == null || branch.getOpcode() != (read ? IFNE : IFEQ)) return false;
            AbstractInsnNode lookup = read
                    ? next(((JumpInsnNode) branch).label) : next(branch);
            if (!local(lookup, ALOAD, 0) || !local(next(lookup), ALOAD, 2)) return false;
            AbstractInsnNode get = next(next(lookup));
            if (!worldCall(get, "f", "(Let;)Laxw;") || !local(next(get), ASTORE, read ? 3 : 4)) return false;

            LabelNode vanilla = new LabelNode();
            LabelNode found = new LabelNode();
            LabelNode server = new LabelNode();
            InsnList fast = new InsnList();
            fast.add(enabled());
            fast.add(new JumpInsnNode(IFEQ, vanilla));
            for (String type : new String[]{WORLD_SERVER, WORLD_SERVER_MULTI}) {
                fast.add(new VarInsnNode(ALOAD, 0));
                fast.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/Object", "getClass", "()Ljava/lang/Class;", false));
                fast.add(new LdcInsnNode(Type.getObjectType(type)));
                fast.add(new JumpInsnNode(IF_ACMPEQ, server));
            }
            fast.add(new JumpInsnNode(GOTO, vanilla));
            fast.add(server);
            fast.add(new VarInsnNode(ALOAD, 0));
            fast.add(new FieldInsnNode(GETFIELD, WORLD, "v", "Laxr;"));
            for (String axis : new String[]{"p", "r"}) {
                fast.add(new VarInsnNode(ALOAD, 2));
                fast.add(new MethodInsnNode(INVOKEVIRTUAL, BLOCK_POS, axis, "()I", false));
                fast.add(new InsnNode(ICONST_4));
                fast.add(new InsnNode(ISHR));
            }
            fast.add(new MethodInsnNode(INVOKEINTERFACE, "axr", "a", "(II)Laxw;", true));
            fast.add(new InsnNode(DUP));
            fast.add(new JumpInsnNode(IFNONNULL, found));
            fast.add(new InsnNode(POP));
            fast.add(vanilla);
            method.instructions.insertBefore(first, fast);
            method.instructions.insert(get, found);
            return true;
        }
        return false;
    }

    private static boolean local(AbstractInsnNode node, int opcode, int slot) {
        return node instanceof VarInsnNode && node.getOpcode() == opcode && ((VarInsnNode) node).var == slot;
    }

    private static boolean worldCall(AbstractInsnNode node, String name, String descriptor) {
        if (!(node instanceof MethodInsnNode) || node.getOpcode() != INVOKEVIRTUAL) return false;
        MethodInsnNode call = (MethodInsnNode) node;
        return WORLD.equals(call.owner) && name.equals(call.name) && descriptor.equals(call.desc);
    }

    private static boolean reservePaletteSpace(MethodNode method) {
        if (!"<init>".equals(method.name) || !"(ILayb;)V".equals(method.desc)) return false;
        for (AbstractInsnNode node : method.instructions) {
            if (node.getOpcode() != INVOKESPECIAL) continue;
            MethodInsnNode call = (MethodInsnNode) node;
            if (!IDENTITY_MAP.equals(call.owner) || !"(I)V".equals(call.desc)
                    || call.getPrevious().getOpcode() != ISHL) continue;
            // The map grows at >= 80%. Keep room for the entry that triggers palette promotion.
            InsnList extra = new InsnList();
            extra.add(enabled());
            extra.add(new InsnNode(ICONST_1));
            extra.add(new InsnNode(ISHL));
            extra.add(new InsnNode(IADD));
            method.instructions.insertBefore(call, extra);
            return true;
        }
        return false;
    }

    private static boolean skipFullBlockMisses(MethodNode method) {
        if (!"a".equals(method.name) || !"(Let;Lbhb;Ljava/util/List;Lbhb;)V".equals(method.desc)
                || (method.access & ACC_STATIC) == 0) return false;
        InsnList code = method.instructions;
        int[] shape = {ALOAD, GETSTATIC, IF_ACMPEQ, ALOAD, ALOAD, INVOKEVIRTUAL, ASTORE,
                ALOAD, ALOAD, INVOKEVIRTUAL, IFEQ, ALOAD, ALOAD, INVOKEINTERFACE, POP, RETURN};
        AbstractInsnNode node = code.getFirst();
        if (node.getOpcode() < 0) node = next(node);
        int[] slots = {3, 3, 0, 4, 1, 4, 2, 4};
        int slot = 0;
        for (int opcode : shape) {
            if (node == null || node.getOpcode() != opcode) return false;
            if (node instanceof VarInsnNode && ((VarInsnNode) node).var != slots[slot++]) return false;
            if (opcode == GETSTATIC) {
                FieldInsnNode field = (FieldInsnNode) node;
                if (!BLOCK.equals(field.owner) || !"k".equals(field.name) || !"Lbhb;".equals(field.desc)) return false;
            }
            if (opcode == INVOKEVIRTUAL) {
                MethodInsnNode call = (MethodInsnNode) node;
                String expected = slot == 3 ? "a(Let;)Lbhb;" : "c(Lbhb;)Z";
                if (!BOUNDING_BOX.equals(call.owner) || !expected.equals(call.name + call.desc)) return false;
            }
            if (node instanceof JumpInsnNode) {
                AbstractInsnNode destination = next(((JumpInsnNode) node).label);
                if (destination == null || destination.getOpcode() != RETURN) return false;
            }
            node = next(node);
        }
        if (node != null) return false;

        LabelNode original = new LabelNode();
        InsnList guard = new InsnList();
        guard.add(new VarInsnNode(ALOAD, 3));
        guard.add(new FieldInsnNode(GETSTATIC, BLOCK, "j", "Lbhb;"));
        guard.add(new JumpInsnNode(IF_ACMPNE, original));
        guard.add(enabled());
        guard.add(new JumpInsnNode(IFEQ, original));
        guard.add(new VarInsnNode(ALOAD, 1));
        guard.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/Object", "getClass", "()Ljava/lang/Class;", false));
        guard.add(new LdcInsnNode(Type.getObjectType(BOUNDING_BOX)));
        guard.add(new JumpInsnNode(IF_ACMPNE, original));
        guard.add(new VarInsnNode(ALOAD, 1));
        for (int corner = 0; corner < 2; corner++) {
            for (String axis : new String[]{"p", "q", "r"}) {
                guard.add(new VarInsnNode(ALOAD, 0));
                guard.add(new MethodInsnNode(INVOKEVIRTUAL, BLOCK_POS, axis, "()I", false));
                guard.add(new InsnNode(I2D));
                if (corner == 1) {
                    guard.add(new InsnNode(DCONST_1));
                    guard.add(new InsnNode(DADD));
                }
            }
        }
        guard.add(new MethodInsnNode(INVOKEVIRTUAL, BOUNDING_BOX, "a", "(DDDDDD)Z", false));
        guard.add(new JumpInsnNode(IFNE, original));
        guard.add(new InsnNode(RETURN));
        guard.add(original);
        code.insert(guard);
        return true;
    }

    private static MethodInsnNode enabled() {
        return new MethodInsnNode(INVOKESTATIC, Type.getInternalName(Kisde1122Adapter.class),
                "allocationOptimizationsEnabled", "()Z", false);
    }

    private static AbstractInsnNode next(AbstractInsnNode node) {
        if (node == null) return null;
        do {
            node = node.getNext();
        } while (node != null && node.getOpcode() < 0);
        return node;
    }

    // Only share the compiler's private foreach array, never a values() result that can escape.
    private static boolean readOnlyLoop(MethodInsnNode call, AbstractInsnNode[] instructions,
                                        Frame<SourceValue>[] frames) {
        AbstractInsnNode store = next(call);
        if (!(store instanceof VarInsnNode) || store.getOpcode() != ASTORE) return false;
        int slot = ((VarInsnNode) store).var;
        int reads = 0;
        for (int i = 0; i < instructions.length; i++) {
            AbstractInsnNode n = instructions[i];
            if (n.getOpcode() != ALOAD || ((VarInsnNode) n).var != slot || frames[i] == null) continue;
            if (!frames[i].getLocal(slot).insns.contains(store)) continue;
            AbstractInsnNode use = next(n);
            if (reads == 0 && use.getOpcode() == ARRAYLENGTH) reads++;
            else if (reads == 1 && use.getOpcode() == ILOAD && next(use).getOpcode() == AALOAD) reads++;
            else return false;
        }
        return reads == 2;
    }

    private void cacheValues(InsnList code, MethodInsnNode call, String array) {
        LabelNode done = new LabelNode();
        InsnList before = new InsnList();
        before.add(new FieldInsnNode(GETSTATIC, target, CACHE, array));
        before.add(new InsnNode(DUP));
        before.add(new JumpInsnNode(IFNONNULL, done));
        before.add(new InsnNode(POP));
        code.insertBefore(call, before);
        InsnList after = new InsnList();
        after.add(enabled());
        after.add(new JumpInsnNode(IFEQ, done));
        after.add(new InsnNode(DUP));
        after.add(new FieldInsnNode(PUTSTATIC, target, CACHE, array));
        after.add(done);
        code.insert(call, after);
    }

    // Keep the original predicates and early returns. Only replace the fixed inventory iterator.
    private static boolean indexHopperSlots(MethodNode method) {
        if (method.maxLocals != 3 || !method.tryCatchBlocks.isEmpty()) return false;
        MethodNode copy = new MethodNode();
        method.accept(copy);
        InsnList fast = copy.instructions;
        AbstractInsnNode first = fast.getFirst();
        if (first.getOpcode() < 0) first = next(first);
        AbstractInsnNode field = next(first);
        if (!(field instanceof FieldInsnNode) || field.getOpcode() != GETFIELD
                || !("L" + NON_NULL_LIST + ";").equals(((FieldInsnNode) field).desc)) return false;
        AbstractInsnNode iterator = next(field);
        if (!(iterator instanceof MethodInsnNode) || !NON_NULL_LIST.equals(((MethodInsnNode) iterator).owner)
                || !"iterator".equals(((MethodInsnNode) iterator).name)) return false;
        AbstractInsnNode store = next(iterator);
        AbstractInsnNode load = next(store);
        AbstractInsnNode hasNext = next(load);
        AbstractInsnNode exit = next(hasNext);
        AbstractInsnNode reload = next(exit);
        AbstractInsnNode item = next(reload);
        if (!(item instanceof MethodInsnNode) || store.getOpcode() != ASTORE
                || load.getOpcode() != ALOAD || exit.getOpcode() != IFEQ
                || reload.getOpcode() != ALOAD || !(hasNext instanceof MethodInsnNode)
                || !"hasNext".equals(((MethodInsnNode) hasNext).name)
                || !"next".equals(((MethodInsnNode) item).name)) return false;
        if (((VarInsnNode) store).var != 1 || ((VarInsnNode) load).var != 1
                || ((VarInsnNode) reload).var != 1) return false;
        for (AbstractInsnNode n = item.getNext(); n != null; n = n.getNext()) {
            if (n instanceof VarInsnNode && ((VarInsnNode) n).var == 1) return false;
        }
        fast.set(iterator, new VarInsnNode(ASTORE, 3));
        fast.insertBefore(store, new InsnNode(ICONST_0));
        fast.set(store, new VarInsnNode(ISTORE, 1));
        fast.set(load, new VarInsnNode(ILOAD, 1));
        fast.insertBefore(hasNext, new VarInsnNode(ALOAD, 3));
        fast.set(hasNext, new MethodInsnNode(INVOKEVIRTUAL, NON_NULL_LIST, "size", "()I", false));
        ((JumpInsnNode) exit).setOpcode(IF_ICMPGE);
        fast.set(reload, new VarInsnNode(ALOAD, 3));
        fast.insertBefore(item, new VarInsnNode(ILOAD, 1));
        fast.insertBefore(item, new IincInsnNode(1, 1));
        fast.set(item, new MethodInsnNode(INVOKEVIRTUAL, NON_NULL_LIST, "get", "(I)Ljava/lang/Object;", false));
        LabelNode original = new LabelNode();
        fast.insert(new JumpInsnNode(IFEQ, original));
        fast.insert(enabled());
        fast.add(original);
        method.instructions.insert(fast);
        return true;
    }
}
