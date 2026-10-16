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
import java.util.concurrent.atomic.AtomicBoolean;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.spongepowered.asm.mixin.transformer.ClassInfo;
import org.spongepowered.asm.util.asm.MixinVerifier;

import com.google.common.base.Predicate;

class Util {
    public static boolean isLoad(AbstractInsnNode insn) {
        return Opcodes.ILOAD <= insn.getOpcode() && insn.getOpcode() <= Opcodes.ALOAD || insn.getOpcode() == Opcodes.IINC;
    }

    public static int getLocalIndex(AbstractInsnNode insn) {
        if (insn instanceof VarInsnNode) {
            return ((VarInsnNode) insn).var;
        }
        if (insn instanceof IincInsnNode) {
            return ((IincInsnNode) insn).var;
        }
        return -1;
    }

    public static Type getElementType(Type arrayType) {
        if (arrayType.equals(BasicInterpreter.NULL_TYPE)) {
            return BasicInterpreter.NULL_TYPE;
        }
        if (arrayType.getSort() != Type.ARRAY) {
            return null;
        }
        return Type.getType(arrayType.getDescriptor().substring(1));
    }

    public static Set<Type> getAllSupertypes(Type type) {
        Set<Type> result = new HashSet<>();
        walkSupertypes(type, result::add);
        return result;
    }

    public static void walkSupertypes(Type startType, Predicate<Type> shouldContinue) {
        Deque<Type> queue = new ArrayDeque<>();
        queue.addLast(startType);

        while (!queue.isEmpty()) {
            Type type = queue.removeFirst();
            if (shouldContinue.test(type)) {
                queue.addAll(Util.directSupertypes(type));
            }
        }
    }

    public static boolean hasSupertype(Type subtype, Type supertype) {
        if (subtype.equals(MixinVerifier.NULL_TYPE)) {
            return true;
        }
        if (supertype.equals(MixinVerifier.NULL_TYPE)) {
            return false;
        }
        boolean[] found = new boolean[1];
        Set<Type> seen = new HashSet<>();
        Util.walkSupertypes(subtype, candidate -> {
            if (found[0]) {
                return false;
            }
            if (candidate.equals(supertype)) {
                found[0] = true;
                return false;
            }
            return seen.add(candidate);
        });
        return found[0];
    }

    private static List<Type> directSupertypes(Type type) {
        List<Type> result = new ArrayList<>();
        if (type.getSort() == Type.ARRAY) {
            Type elementType = Util.getElementType(type);
            if (elementType.getSort() < Type.ARRAY || elementType.equals(MixinVerifier.OBJECT_TYPE)) {
                result.add(MixinVerifier.OBJECT_TYPE);
                result.add(Type.getObjectType("java/io/Serializable"));
                result.add(Type.getObjectType("java/lang/Cloneable"));
            } else {
                for (Type elementSupertype : Util.directSupertypes(elementType)) {
                    result.add(Type.getType("[" + elementSupertype));
                }
            }
        } else {
            ClassInfo info = ClassInfo.forName(type.getInternalName());
            if (info.getSuperName() != null) {
                result.add(Type.getObjectType(info.getSuperName()));
            }
            for (String interfaceName : info.getInterfaces()) {
                result.add(Type.getObjectType(interfaceName));
            }
        }
        return result;
    }
}
