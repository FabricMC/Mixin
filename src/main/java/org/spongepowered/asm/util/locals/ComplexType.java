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
import java.util.Objects;
import java.util.Set;

import org.objectweb.asm.Type;
import org.objectweb.asm.tree.analysis.BasicInterpreter;

import com.google.common.base.Joiner;
import com.google.common.base.Strings;

public class ComplexType {
    // No bound is a direct subtype (or thus supertype) of any other bound
    private final Set<Type> bounds;

    private ComplexType(Set<Type> bounds) {
        this.bounds = bounds.size() == 1 ? Collections.singleton(bounds.iterator().next()) : bounds;
    }

    public ComplexType(Type bound) {
        this.bounds = Collections.singleton(bound);
    }

    public int getSize() {
        return this.bounds.iterator().next().getSize();
    }

    public Set<Type> getBounds() {
        return this.bounds;
    }

    public ComplexType arrayType(int enclosingDims) {
        String prefix = Strings.repeat("[", enclosingDims);
        Set<Type> newBounds = new HashSet<>();
        for (Type bound : this.bounds) {
            newBounds.add(Type.getType(prefix + bound));
        }
        return new ComplexType(newBounds);
    }

    public ComplexType getElementType() {
        Set<Type> newBounds = new HashSet<>();
        for (Type bound : this.bounds) {
            newBounds.add(Util.getElementType(bound));
        }
        return new ComplexType(newBounds);
    }

    public static ComplexType getCommonSupertype(ComplexType left, ComplexType right) {
        int kind = left.getKind();
        if (kind != right.getKind()) {
            return null;
        }

        if (left.equals(right) || right.bounds.contains(BasicInterpreter.NULL_TYPE)) {
            return left;
        }
        if (left.bounds.contains(BasicInterpreter.NULL_TYPE)) {
            return right;
        }
        if (kind == Type.INT) {
            return new ComplexType(Type.INT_TYPE);
        }

        Set<Type> allRightSupers = new HashSet<>();
        for (Type rightBound : right.bounds) {
            Util.walkSupertypes(rightBound, allRightSupers::add);
        }
        Set<Type> allFinalSupers = new HashSet<>();
        Set<Type> finalBounds = new HashSet<>();
        for (Type leftBound : left.bounds) {
            Util.walkSupertypes(leftBound, superType -> {
                if (allRightSupers.contains(superType)) {
                    // We want to add this as a bound
                    if (allFinalSupers.contains(superType)) {
                        // We've already got it covered
                        return false;
                    }
                    // It's new but it might supersede some existing bounds
                    Util.walkSupertypes(superType, superSuperType -> {
                        if (finalBounds.remove(superSuperType)) {
                            // We already have this as a bound
                            // We therefore must know about all its supertypes already, so don't need to add them to
                            // allFinalSupers
                            // We also know none of *this* supertype's supertypes will be bounds themselves
                            return false;
                        }
                        if (!allFinalSupers.add(superSuperType)) {
                            // We've already seen it and therefore its supertypes
                            return false;
                        }
                        return true;
                    });
                    finalBounds.add(superType);
                    return false;
                }
                // This supertype isn't shared, keep looking
                return true;
            });
        }
        return new ComplexType(finalBounds);
    }

    private int getKind() {
        int sort = this.bounds.iterator().next().getSort();
        switch (sort) {
            case Type.BOOLEAN:
            case Type.CHAR:
            case Type.BYTE:
            case Type.SHORT:
            case Type.INT:
                return Type.INT;
            case Type.FLOAT:
            case Type.LONG:
            case Type.DOUBLE:
                return sort;
            case Type.ARRAY:
            case Type.OBJECT:
                return Type.OBJECT;
            default:
                throw new IllegalStateException();
        }
    }

    @Override
    public boolean equals(Object o) {
        if (o == this) return true;
        if (!(o instanceof ComplexType)) return false;
        ComplexType that = (ComplexType) o;
        return Objects.equals(this.bounds, that.bounds);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(this.bounds);
    }

    @Override
    public String toString() {
        return Joiner.on(" & ").join(this.bounds);
    }
}
