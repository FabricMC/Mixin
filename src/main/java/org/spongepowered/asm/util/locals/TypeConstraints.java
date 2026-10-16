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
import org.spongepowered.asm.util.asm.MixinVerifier;

import com.google.common.base.Strings;

public class TypeConstraints {
    private ComplexType inputType;
    private int minArrayDepth;
    private int smallArrayDepth = -1;
    private final Set<Type> requiredSupertypes = new HashSet<>();
    private final List<Map.Entry<TypeConstraints, Integer>> trickyConstraints = new ArrayList<>();
    private final List<TypeConstraints> downstream = new ArrayList<>();
    private Type hardConstraint = MixinVerifier.OBJECT_TYPE;
    private final Set<Type> softConstraints = new HashSet<>();
    private final Set<Type> allSupertypes = new HashSet<>();

    {
        this.allSupertypes.add(MixinVerifier.OBJECT_TYPE);
    }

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
        this.requireArrayType(arrayDepth);
        this.smallArrayDepth = arrayDepth;
    }

    public void requireSubtype(Type expected) {
        this.requiredSupertypes.add(expected);
    }

    public void requireSubtypeOfElementType(TypeConstraints arrayConstraints, int arrayDepth) {
        arrayConstraints.downstream.add(this);
        this.trickyConstraints.add(new AbstractMap.SimpleEntry<>(arrayConstraints, arrayDepth));
    }

    public List<TypeConstraints> getDownstream() {
        return this.downstream;
    }

    public void solveLocal() {
        for (Type requiredSupertype : this.requiredSupertypes) {
            this.addConstraint(requiredSupertype);
        }
        if (this.isUnsolvable()) {
            return;
        }
        if (this.minArrayDepth > 0) {
            Optional<Type> requiredElementType = this.inputType.getBounds().stream()
                    .filter(it -> it.getSort() == Type.ARRAY && it.getDimensions() >= this.minArrayDepth)
                    .map(it -> Type.getType(it.getDescriptor().substring(this.minArrayDepth)))
                    .findFirst();
            if (requiredElementType.isPresent()) {
                Type elementType = requiredElementType.get();
                if (elementType.getSort() >= Type.ARRAY) {
                    elementType = MixinVerifier.OBJECT_TYPE;
                }
                this.addHardConstraint(Type.getType(Strings.repeat("[", this.minArrayDepth) + elementType));
            } else {
                String prefix = Strings.repeat("[", this.minArrayDepth - 1);
                this.addSoftConstraint(Type.getType(prefix + "Ljava/lang/Cloneable;"));
                this.addSoftConstraint(Type.getType(prefix + "Ljava/io/Serializable;"));
            }
        }
    }

    public boolean solveGlobal() {
        if (this.isUnsolvable()) {
            return false;
        }
        boolean changed = false;
        for (Map.Entry<TypeConstraints, Integer> entry : this.trickyConstraints) {
            TypeConstraints arrayConstraints = entry.getKey();
            int arrayDepth = entry.getValue();

            if (arrayConstraints.isUnsolvable()) {
                this.markUnsolvable();
                return true;
            }

            changed |= this.addHardConstraint(Type.getType(arrayConstraints.hardConstraint.getDescriptor().substring(arrayDepth)));
            for (Type softConstraint : arrayConstraints.softConstraints) {
                changed |= this.addSoftConstraint(Type.getType(softConstraint.getDescriptor().substring(arrayDepth)));
            }
        }
        return changed;
    }

    private boolean addConstraint(Type constraint) {
        if (this.isSoftConstraint(constraint)) {
            return this.addSoftConstraint(constraint);
        } else {
            return this.addHardConstraint(constraint);
        }
    }

    private boolean addHardConstraint(Type constraint) {
        if (this.isUnsolvable() || allSupertypes.contains(constraint)) {
            return false;
        }
        if (!Util.hasSupertype(constraint, this.hardConstraint)) {
            // Conflict
            this.markUnsolvable();
            return true;
        }

        Util.walkSupertypes(constraint, supertype -> {
            // Didn't have a soft constraint and didn't know about the supertype
            //  true - might supersede some other soft constraints
            // Didn't have a soft constraint but knew about the supertype
            //  false - could we have a soft constraint on a broader supertype? no, we knew about it and so it must be superseded by some other constraint
            // Had a soft constraint but didn't know about the supertype
            //  false - no need to consider any further supertypes since we had a soft constraint so they're registered already
            // Had a soft constraint and knew about the supertype
            //  false - it's removed so we've superseded it
            return !this.softConstraints.remove(supertype) && this.allSupertypes.add(supertype);
        });

        this.hardConstraint = constraint;
        return true;
    }

    private boolean addSoftConstraint(Type constraint) {
        if (this.isUnsolvable() || allSupertypes.contains(constraint)) {
            return false;
        }
        if (constraint.getSort() == Type.ARRAY) {
            // NB must be an interface array
            this.addHardConstraint(Type.getType(Strings.repeat("[", constraint.getDimensions()) + "Ljava/lang/Object;"));
            if (this.isUnsolvable()) {
                return true;
            }
        }

        Util.walkSupertypes(constraint, supertype -> {
            // Didn't have a soft constraint and didn't know about the supertype
            //  true - might supersede some other soft constraints
            // Didn't have a soft constraint but knew about the supertype
            //  false - could we have a soft constraint on a broader supertype? no, we knew about it and so it must be superseded by some other constraint
            // Had a soft constraint but didn't know about the supertype
            //  false - no need to consider any further supertypes since we had a soft constraint so they're registered already
            // Had a soft constraint and knew about the supertype
            //  false - it's removed so we've superseded it
            return !this.softConstraints.remove(supertype) && this.allSupertypes.add(supertype);
        });

        this.softConstraints.add(constraint);

        return true;
    }

    private boolean isSoftConstraint(Type type) {
        if (type.getSort() == Type.ARRAY) {
            Type elementType = type.getElementType();
            return elementType.getSort() == Type.OBJECT && this.isSoftConstraint(elementType);
        }
        return ClassInfo.forName(type.getInternalName()).isInterface();
    }

    private boolean isUnsolvable() {
        return this.hardConstraint.equals(MixinVerifier.NULL_TYPE);
    }

    private void markUnsolvable() {
        this.hardConstraint = MixinVerifier.NULL_TYPE;
        this.softConstraints.clear();
    }

    public void test() {
        if (this.isUnsolvable()) {
            return;
        }
        if (this.smallArrayDepth > 0 && !this.hardConstraint.equals(Type.getType(boolean[].class)) && !this.hardConstraint.equals(Type.getType(byte[].class))) {
            System.err.println("aaa");
        }
        if (this.minArrayDepth > 0 && (this.hardConstraint.getSort() != Type.ARRAY || this.hardConstraint.getDimensions() < this.minArrayDepth)) {
            System.err.println("bbb");
        }
    }
}
