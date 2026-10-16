/*
 * This file is part of Mixin, licensed under the MIT License (MIT).
 *
 * Copyright (c) SpongePowered <https://www.spongepowered.org>
 * Copyright (c) contributors
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package org.spongepowered.asm.util.locals;

import java.util.*;
import java.util.function.IntFunction;

import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;
import org.spongepowered.asm.util.Constants;
import org.spongepowered.asm.util.asm.ASM;

import static org.objectweb.asm.Opcodes.*;

public class UseSiteTypeInferenceInterpreter extends Interpreter<BaseValue> {
    private final ClassNode currentClass;
    private final MethodNode currentMethod;
    private final SimpleInterpreter delegate;
    private final List<AbstractInsnNode> unknownLoads = new ArrayList<>();
    private final Map<AbstractInsnNode, Integer> unknownLoadIndex = new IdentityHashMap<>();
    private final Map<AbstractInsnNode, Type> knownLoadTypes = new IdentityHashMap<>();
    private final Map<AbstractInsnNode, TypeConstraints> constraintsByLoad = new IdentityHashMap<>();
    private final IntFunction<TypeConstraints> loadLookup =
            index -> this.constraintsByLoad.get(this.unknownLoads.get(index));

    private UseSiteTypeInferenceInterpreter(ClassNode currentClass, MethodNode currentMethod) {
        super(ASM.API_VERSION);
        this.currentClass = currentClass;
        this.currentMethod = currentMethod;
        this.indexLoads();
//        this.delegate = new MixinVerifier(
//                ASM.API_VERSION,
//                Type.getObjectType(currentClass.name),
//                Type.getObjectType(currentClass.superName),
//                currentClass.interfaces.stream().map(Type::getObjectType).collect(Collectors.toList()),
//                Bytecode.hasFlag(currentClass, ACC_INTERFACE)
//        );
        this.delegate = new SimpleInterpreter();
    }

    private void run() {
        try {
            Frame<BaseValue>[] frames = new Analyzer<>(this).analyze(this.currentClass.name, this.currentMethod);
            this.constrainKnownLocals(frames);

            this.solveConstraints();
            int x = 0;
        } catch (AnalyzerException ex) {
            ex.printStackTrace();
        }
    }

    public static void test(ClassNode classNode, MethodNode method) {
        new UseSiteTypeInferenceInterpreter(classNode, method).run();
    }

    @Override
    public BaseValue newValue(Type type) {
        return wrapUntracked(delegate.newValue(type));
    }

    @Override
    public BaseValue newOperation(AbstractInsnNode insn) throws AnalyzerException {
        return wrapUntracked(delegate.newOperation(insn));
    }

    @Override
    public BaseValue copyOperation(AbstractInsnNode insn, BaseValue value) throws AnalyzerException {
        if (insn.getOpcode() == ALOAD) {
            Integer loadIndex = this.unknownLoadIndex.get(insn);
            if (loadIndex == null) {
                return value;
            }
            this.constraintsByLoad.get(insn).offerInputType(value.getType());
            if (value instanceof TrackedValue) {
                return ((TrackedValue) value).withLoad(loadIndex);
            }
            return new TrackedValue(value.getType(), loadIndex);
        }
        return value;
    }

    @Override
    public BaseValue unaryOperation(AbstractInsnNode insn, BaseValue value) throws AnalyzerException {
        if (value instanceof TrackedValue) {
            TrackedValue tracked = (TrackedValue) value;
            switch (insn.getOpcode()) {
                case GETFIELD:
                    tracked.requireSubtype(Type.getObjectType(((FieldInsnNode) insn).owner), this.loadLookup);
                    break;
                case ARRAYLENGTH:
                    tracked.requireArrayType(this.loadLookup);
                    break;
                case ATHROW:
                    tracked.requireSubtype(Type.getObjectType("java/lang/Throwable"), this.loadLookup);
                    break;
                case PUTSTATIC:
                    tracked.requireSubtype(Type.getType(((FieldInsnNode) insn).desc), this.loadLookup);
                    break;
            }
        }
        return wrapUntracked(delegate.unaryOperation(insn, null));
    }

    @Override
    public BaseValue binaryOperation(AbstractInsnNode insn, BaseValue value1, BaseValue value2) throws AnalyzerException {
        if (value1 instanceof TrackedValue) {
            TrackedValue tracked = (TrackedValue) value1;
            switch (insn.getOpcode()) {
                case IALOAD:
                    tracked.requireSubtype(Type.getType("[I"), this.loadLookup);
                    break;
                case LALOAD:
                    tracked.requireSubtype(Type.getType("[J"), this.loadLookup);
                    break;
                case FALOAD:
                    tracked.requireSubtype(Type.getType("[F"), this.loadLookup);
                    break;
                case DALOAD:
                    tracked.requireSubtype(Type.getType("[D"), this.loadLookup);
                    break;
                case AALOAD:
                    tracked.requireSubtype(Type.getType("[Ljava/lang/Object;"), this.loadLookup);
                    return tracked.elementValue();
                case BALOAD:
                    tracked.requireSmallArrayType(this.loadLookup);
                    break;
                case CALOAD:
                    tracked.requireSubtype(Type.getType("[C"), this.loadLookup);
                    break;
                case SALOAD:
                    tracked.requireSubtype(Type.getType("[S"), this.loadLookup);
                    break;
                case PUTFIELD:
                    tracked.requireSubtype(Type.getObjectType(((FieldInsnNode) insn).owner), this.loadLookup);
                    break;
            }
        }
        if (value2 instanceof TrackedValue) {
            TrackedValue tracked = (TrackedValue) value2;
            switch (insn.getOpcode()) {
                case PUTFIELD:
                    tracked.requireSubtype(Type.getType(((FieldInsnNode) insn).desc), this.loadLookup);
                    break;
            }
        }
        return wrapUntracked(delegate.binaryOperation(insn, null, null));
    }

    @Override
    public BaseValue ternaryOperation(AbstractInsnNode insn, BaseValue value1, BaseValue value2, BaseValue value3) throws AnalyzerException {
        if (value1 instanceof TrackedValue) {
            TrackedValue tracked = (TrackedValue) value1;
            switch (insn.getOpcode()) {
                case IASTORE:
                    tracked.requireSubtype(Type.getType("[I"), this.loadLookup);
                    break;
                case LASTORE:
                    tracked.requireSubtype(Type.getType("[J"), this.loadLookup);
                    break;
                case FASTORE:
                    tracked.requireSubtype(Type.getType("[F"), this.loadLookup);
                    break;
                case DASTORE:
                    tracked.requireSubtype(Type.getType("[D"), this.loadLookup);
                    break;
                case AASTORE:
                    tracked.requireSubtype(Type.getType("[Ljava/lang/Object;"), this.loadLookup);
                    break;
                case BASTORE:
                    tracked.requireSmallArrayType(this.loadLookup);
                    break;
                case CASTORE:
                    tracked.requireSubtype(Type.getType("[C"), this.loadLookup);
                    break;
                case SASTORE:
                    tracked.requireSubtype(Type.getType("[S"), this.loadLookup);
                    break;
            }
        }
        if (value3 instanceof TrackedValue) {
            TrackedValue tracked = (TrackedValue) value3;
            if (value1 instanceof TrackedValue) {
                tracked.requireSubtypeOfElementType((TrackedValue) value1, this.loadLookup);
            } else {
                tracked.requireSubtype(value1.getType().getElementType(), this.loadLookup);
            }
        }

        return wrapUntracked(delegate.ternaryOperation(insn, null, null, null));
    }

    @Override
    public BaseValue naryOperation(AbstractInsnNode insn, List<? extends BaseValue> values) throws AnalyzerException {
        List<Type> expected = new ArrayList<>();
        switch (insn.getOpcode()) {
            case INVOKEVIRTUAL:
            case INVOKEINTERFACE:
                expected.add(Type.getObjectType(((MethodInsnNode) insn).owner));
                break;
            case INVOKESPECIAL:
                MethodInsnNode call = (MethodInsnNode) insn;
                if (call.name.equals(Constants.CTOR)) {
                    expected.add(Type.getObjectType(call.owner));
                } else {
                    expected.add(Type.getObjectType(this.currentClass.name));
                }
        }
        if (insn instanceof MethodInsnNode) {
            expected.addAll(Arrays.asList(Type.getArgumentTypes(((MethodInsnNode) insn).desc)));
        } else if (insn instanceof InvokeDynamicInsnNode) {
            expected.addAll(Arrays.asList(Type.getArgumentTypes(((InvokeDynamicInsnNode) insn).desc)));
        }
        for (int i = 0; i < values.size(); i++) {
            BaseValue value = values.get(i);
            if (value instanceof TrackedValue) {
                ((TrackedValue) value).requireSubtype(expected.get(i), this.loadLookup);
            }
        }
        return wrapUntracked(delegate.naryOperation(insn, null));
    }

    @Override
    public void returnOperation(AbstractInsnNode insn, BaseValue value, BaseValue expected) throws AnalyzerException {
        if (value instanceof TrackedValue) {
            ((TrackedValue) value).requireSubtype(expected.getType(), this.loadLookup);
        }
    }

    @Override
    public BaseValue merge(BaseValue value1, BaseValue value2) {
        if (value1.equals(value2)) {
            return value1;
        }

        boolean tracked1 = value1 instanceof TrackedValue;
        boolean tracked2 = value2 instanceof TrackedValue;
        if (tracked1 && tracked2) {
            return TrackedValue.union((TrackedValue) value1, (TrackedValue) value2);
        }
        if (tracked1) {
            return value1;
        }
        if (tracked2) {
            return value2;
        }

        if (value1.getType() == null || value2.getType() == null) {
            return new BaseValue(null);
        }

        return new BaseValue(ComplexType.getCommonSupertype(value1.getType(), value2.getType()));
    }

    private static BaseValue wrapUntracked(BasicValue value) {
        if (value == null) {
            return null;
        }
        if (value.getType() == null) {
            return new BaseValue(null);
        }
        return new BaseValue(new ComplexType(value.getType()));
    }

    private void indexLoads() {
        InsnList insns = this.currentMethod.instructions;
        List<LocalVariableNode> locals = /*this.currentMethod.localVariables != null ? this.currentMethod.localVariables :*/ Collections.emptyList();
        LocalVariableNode[][] localsByStartIndex = new LocalVariableNode[this.currentMethod.instructions.size()][this.currentMethod.maxLocals];

        long[] lvtEvents = new long[locals.size() * 2];
        int nextEvent = 0;
        for (LocalVariableNode local : locals) {
            localsByStartIndex[insns.indexOf(local.start)][local.index] = local;
            lvtEvents[nextEvent++] = LvtEvent.of(insns.indexOf(local.start), local.index, true);
            lvtEvents[nextEvent++] = LvtEvent.of(insns.indexOf(local.end), local.index, false);
        }
        Arrays.sort(lvtEvents);
        nextEvent = 0;

        LocalVariableNode[] knownLocals = new LocalVariableNode[this.currentMethod.maxLocals];
        for (int pc = 0; pc < insns.size(); pc++) {
            AbstractInsnNode insn = insns.get(pc);

            while (nextEvent < lvtEvents.length) {
                long event = lvtEvents[nextEvent];
                if (LvtEvent.getPc(event) != pc) {
                    break;
                }
                nextEvent++;

                int localIndex = LvtEvent.getLocalIndex(event);
                knownLocals[localIndex] = LvtEvent.isStart(event) ? localsByStartIndex[pc][localIndex] : null;
            }

            if (Util.isLoad(insn)) {
                LocalVariableNode knownLocal = knownLocals[Util.getLocalIndex(insn)];
                if (knownLocal == null) {
                    int index = this.unknownLoads.size();
                    this.unknownLoads.add(insn);
                    this.unknownLoadIndex.put(insn, index);
                    this.constraintsByLoad.put(insn, new TypeConstraints());
                } else {
                    this.knownLoadTypes.put(insn, Type.getType(knownLocal.desc));
                }
            }
        }
    }

    private void constrainKnownLocals(Frame<BaseValue>[] frames) {
        if (this.currentMethod.localVariables == null) {
            return;
        }
        InsnList insns = this.currentMethod.instructions;

        for (LocalVariableNode local : this.currentMethod.localVariables) {
            int start = insns.indexOf(local.start);
            int end = insns.indexOf(local.end);
            Type localType = Type.getType(local.desc);

            for (int pc = start; pc < end; pc++) {
                Frame<BaseValue> frame = frames[pc];
                if (frame == null) {
                    continue;
                }

                BaseValue localValue = frame.getLocal(local.index);
                if (localValue instanceof TrackedValue) {
                    ((TrackedValue) localValue).requireSubtype(localType, this.loadLookup);
                }
            }
        }
    }

    private void solveConstraints() {
        for (TypeConstraints constraints : this.constraintsByLoad.values()) {
            constraints.solveLocal();
        }

        LinkedHashSet<TypeConstraints> queue = new LinkedHashSet<>(this.constraintsByLoad.values());
        while (!queue.isEmpty()) {
            Iterator<TypeConstraints> iter = queue.iterator();
            TypeConstraints next = iter.next();
            iter.remove();

            if (next.solveGlobal()) {
                queue.addAll(next.getDownstream());
            }
        }

        for (TypeConstraints constraints : this.constraintsByLoad.values()) {
            constraints.test();
        }
    }

    private static class LvtEvent {
        public static long of(int pc, int localIndex, boolean isStart) {
            long startFlag = isStart ? 1 : 0;
            return ((long) pc << 33) | (startFlag << 32) | localIndex;
        }

        public static int getPc(long event) {
            return (int) (event >>> 33);
        }

        public static int getLocalIndex(long event) {
            return (int) event;
        }

        public static boolean isStart(long event) {
            return ((event >>> 32) & 1) != 0;
        }
    }
}
