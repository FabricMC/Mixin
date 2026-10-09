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

import org.objectweb.asm.Type;
import org.spongepowered.asm.mixin.transformer.ClassInfo;

import com.google.common.base.Strings;

public class TypeConstraints {
    private ComplexType inputType;
    private int minArrayDepth;
    private int smallArrayDepth = -1;
    private final Set<Type> hardConstraints = new HashSet<>();
    private final Set<Type> softConstraints = new HashSet<>();
    private final List<Map.Entry<TrackedValue, Integer>> trickyConstraints = new ArrayList<>();

    public void offerInputType(ComplexType inputType) {
        if (this.inputType == null) {
            this.inputType = inputType;
        } else {
            this.inputType = ComplexType.getCommonSupertype(this.inputType, inputType);
        }
    }

    public void requireArrayType(int minDepth) {
        this.minArrayDepth = Math.max(this.minArrayDepth, minDepth);
    }

    public void requireSmallArrayType(int arrayDepth) {
        this.smallArrayDepth = arrayDepth;
    }

    public void requireSubtype(Type expected) {
        if (expected.getSort() == Type.ARRAY) {
            Type elementType = expected.getElementType();
            if (elementType.getSort() == Type.OBJECT) {
                if (ClassInfo.forName(elementType.getInternalName()).isInterface()) {
                    this.softConstraints.add(expected);
                    this.hardConstraints.add(Type.getType(Strings.repeat("[", expected.getDimensions()) + "Ljava/lang/Object;"));
                    return;
                }
            }
        } else if (expected.getSort() == Type.OBJECT) {
            if (ClassInfo.forName(expected.getInternalName()).isInterface()) {
                this.softConstraints.add(expected);
                return;
            }
        }
        this.hardConstraints.add(expected);
    }

    public void requireSubtypeOfElementType(TrackedValue arrayValue, int arrayDepth) {
        this.trickyConstraints.add(new AbstractMap.SimpleEntry<>(arrayValue, arrayDepth));
    }
}
