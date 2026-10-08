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

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.spongepowered.asm.mixin.transformer.ClassInfo;

import com.google.common.base.Strings;

class Util {
    public static boolean isStore(AbstractInsnNode insn) {
        return Opcodes.ISTORE <= insn.getOpcode() && insn.getOpcode() <= Opcodes.ASTORE;
    }

    public static Type getElementType(Type arrayType) {
        if (arrayType.equals(BasicInterpreter.NULL_TYPE)) {
            return BasicInterpreter.NULL_TYPE;
        }
        return Type.getType(arrayType.getDescriptor().substring(1));
    }

    public static Set<Type> getAllSupertypes(Type type) {
        if (type.getSort() < Type.ARRAY) {
            return Collections.singleton(type);
        }

        Set<Type> result = new HashSet<>();
        result.add(type);

        if (type.getSort() == Type.ARRAY) {
            int dims = type.getDimensions();
            Type innermostType = type.getElementType();

            for (int nestingLevel = 0; nestingLevel < dims; nestingLevel++) {
                String prefix = Strings.repeat("[", nestingLevel);
                result.add(Type.getType(prefix + "Ljava/lang/Object;"));
                result.add(Type.getType(prefix + "Ljava/lang/Cloneable;"));
                result.add(Type.getType(prefix + "Ljava/io/Serializable;"));
            }

            String prefix = Strings.repeat("[", dims);
            for (Type innermostSuperType : getAllSupertypes(innermostType)) {
                result.add(Type.getType(prefix + innermostSuperType.getDescriptor()));
            }
            return result;
        }

        ClassInfo info = ClassInfo.forName(type.getInternalName());
        if (info.getSuperName() != null) {
            result.addAll(getAllSupertypes(Type.getObjectType(info.getSuperName())));
        }
        for (String interfaceName : info.getInterfaces()) {
            result.addAll(getAllSupertypes(Type.getObjectType(interfaceName)));
        }

        return result;
    }
}
