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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Interpreter;
import org.spongepowered.asm.util.Constants;
import org.spongepowered.asm.util.asm.ASM;
import org.spongepowered.asm.util.asm.MixinVerifier;

import static org.objectweb.asm.Opcodes.*;

class UseSiteTypeInferenceInterpreter extends Interpreter<BaseValue> {
    private final ClassNode currentClass;
    private final SimpleInterpreter delegate;

    private UseSiteTypeInferenceInterpreter(ClassNode currentClass) {
        super(ASM.API_VERSION);
        this.currentClass = currentClass;
//        this.delegate = new MixinVerifier(
//                ASM.API_VERSION,
//                Type.getObjectType(currentClass.name),
//                Type.getObjectType(currentClass.superName),
//                currentClass.interfaces.stream().map(Type::getObjectType).collect(Collectors.toList()),
//                Bytecode.hasFlag(currentClass, ACC_INTERFACE)
//        );
        this.delegate = new SimpleInterpreter();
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
        if (insn.getOpcode() == ASTORE) {
            if (value instanceof TrackedValue) {
                return new TrackedLocalValue((TrackedValue) value);
            }
            return new TrackedLocalValue(((UntrackedValue) value).getType());
        }
        return value;
    }

    @Override
    public BaseValue unaryOperation(AbstractInsnNode insn, BaseValue value) throws AnalyzerException {
        if (value instanceof TrackedValue) {
            TrackedValue tracked = (TrackedValue) value;
            switch (insn.getOpcode()) {
                case GETFIELD:
                    tracked.requireSubtype(Type.getObjectType(((FieldInsnNode) insn).owner));
                    break;
                case ARRAYLENGTH:
                    tracked.requireArrayType();
                    break;
                case ATHROW:
                    tracked.requireSubtype(Type.getObjectType("java/lang/Throwable"));
                    break;
                case PUTSTATIC:
                    tracked.requireSubtype(Type.getType(((FieldInsnNode) insn).desc));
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
                    tracked.requireSubtype(Type.getType("[I"));
                    break;
                case LALOAD:
                    tracked.requireSubtype(Type.getType("[L"));
                    break;
                case FALOAD:
                    tracked.requireSubtype(Type.getType("[F"));
                    break;
                case DALOAD:
                    tracked.requireSubtype(Type.getType("[D"));
                    break;
                case AALOAD:
                    tracked.requireSubtype(Type.getType("[Ljava/lang/Object;"));
                    return new TrackedArrayValue(tracked);
                case BALOAD:
                    tracked.requireSmallArrayType();
                    break;
                case CALOAD:
                    tracked.requireSubtype(Type.getType("[C"));
                    break;
                case SALOAD:
                    tracked.requireSubtype(Type.getType("[S"));
                    break;
                case PUTFIELD:
                    tracked.requireSubtype(Type.getObjectType(((FieldInsnNode) insn).owner));
                    break;
            }
        }
        if (value2 instanceof TrackedValue) {
            TrackedValue tracked = (TrackedValue) value2;
            switch (insn.getOpcode()) {
                case PUTFIELD:
                    tracked.requireSubtype(Type.getType(((FieldInsnNode) insn).desc));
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
                    tracked.requireSubtype(Type.getType("[I"));
                    break;
                case LASTORE:
                    tracked.requireSubtype(Type.getType("[L"));
                    break;
                case FASTORE:
                    tracked.requireSubtype(Type.getType("[F"));
                    break;
                case DASTORE:
                    tracked.requireSubtype(Type.getType("[D"));
                    break;
                case AASTORE:
                    tracked.requireSubtype(Type.getType("[Ljava/lang/Object;"));
                    break;
                case BASTORE:
                    tracked.requireSmallArrayType();
                    break;
                case CASTORE:
                    tracked.requireSubtype(Type.getType("[C"));
                    break;
                case SASTORE:
                    tracked.requireSubtype(Type.getType("[S"));
                    break;
            }
        }
        if (value3 instanceof TrackedValue) {
            TrackedValue tracked = (TrackedValue) value3;
            if (value1 instanceof TrackedValue) {
                tracked.requireSubtypeOfElementType((TrackedValue) value1);
            } else {
                tracked.requireSubtype(Util.getElementType(((UntrackedValue) value1).getType()));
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
                ((TrackedValue) value).requireSubtype(expected.get(i));
            }
        }
        return wrapUntracked(delegate.naryOperation(insn, null));
    }

    @Override
    public void returnOperation(AbstractInsnNode insn, BaseValue value, BaseValue expected) throws AnalyzerException {
        if (value instanceof TrackedValue) {
            ((TrackedValue) value).requireSubtype(((UntrackedValue) expected).getType());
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
            return new TrackedMergedValue((TrackedValue) value1, (TrackedValue) value2);
        }
        if (tracked1) {
            return value1;
        }
        if (tracked2) {
            return value2;
        }

        UntrackedValue untracked1 = (UntrackedValue) value1;
        UntrackedValue untracked2 = (UntrackedValue) value2;

        if (untracked1.getType() == null || untracked2.getType() == null) {
            return new UntrackedValue(null);
        }

        // TODO maybe
        return new UntrackedValue(MixinVerifier.getCommonSupertype(untracked1.getType(), untracked2.getType()));
    }

    private static UntrackedValue wrapUntracked(BasicValue value) {
        return value == null ? null : new UntrackedValue(value.getType());
    }

    private static BasicValue unwrapUntracked(BaseValue value) {
        return new BasicValue(((UntrackedValue) value).getType());
    }
}
