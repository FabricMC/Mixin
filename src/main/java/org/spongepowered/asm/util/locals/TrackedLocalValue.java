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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import org.objectweb.asm.Type;
import org.objectweb.asm.tree.analysis.BasicInterpreter;

public class TrackedLocalValue extends TrackedValue {
    private final Supplier<Type> assignedTypeProvider;
    private boolean mustBeAssignedType;
    private boolean mustBeArrayType;
    private final Set<Type> requiredSupertypes = new HashSet<>();
    private final List<TrackedValue> subtypeOfElementTypeConstraints = new ArrayList<>();

    public TrackedLocalValue(Supplier<Type> assignedTypeProvider) {
        this.assignedTypeProvider = assignedTypeProvider;
    }

    @Override
    public Type solveImpl() {
        Type
        if (this.assignedType == null) {
            this.assignedType = this.parent.solve();
        }
        if (this.mustBeAssignedType) {
            return this.assignedType;
        }
        if (this.mustBeArrayType) {
            Type baseElementType = Util.getElementType(this.assignedType);
            if (baseElementType.getSort() >= Type.ARRAY) {
                baseElementType = Type.getObjectType("java/lang/Object");
            }
            this.requireSubtype(Type.getType("[" + baseElementType));
        }
        for (TrackedValue constraint : this.subtypeOfElementTypeConstraints) {
            this.requireSubtype(Util.getElementType(constraint.solve()));
        }

        if (this.requiredSupertypes.isEmpty()) {
            return Type.getObjectType("java/lang/Object");
        }
        if (this.requiredSupertypes.size() == 1) {
            return this.requiredSupertypes.iterator().next();
        }
        return BasicInterpreter.NULL_TYPE;
    }

    @Override
    public void requireArrayType() {
        this.mustBeArrayType = true;
    }

    @Override
    public void requireSmallArrayType() {
        this.mustBeAssignedType = true;
    }

    @Override
    public void requireSubtype(Type expected) {
        this.requiredSupertypes.remove(expected);
        if (!this.requiredSupertypes.isEmpty()) {
            this.requiredSupertypes.removeAll(Util.getAllSupertypes(expected));
        }
        this.requiredSupertypes.add(expected);
    }

    @Override
    public void requireSubtypeOfElementType(TrackedValue arrayValue) {
        this.subtypeOfElementTypeConstraints.add(arrayValue);
    }
}
