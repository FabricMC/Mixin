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

import java.util.Arrays;
import java.util.BitSet;
import java.util.Objects;
import java.util.function.IntFunction;

import org.objectweb.asm.Type;

public class TrackedValue extends BaseValue {
    private final int baseDepth;
    private final BitSet[] relevantLoadsByDepth;

    private TrackedValue(ComplexType type, int baseDepth, BitSet[] relevantLoadsByDepth) {
        super(type);
        this.baseDepth = baseDepth;
        this.relevantLoadsByDepth = relevantLoadsByDepth;
    }

    public TrackedValue(ComplexType type, int load) {
        this(type, 0, new BitSet[]{new BitSet()});
        this.relevantLoadsByDepth[0].set(load);
    }

    @Override
    public int getSize() {
        return 1;
    }

    @Override
    public TrackedValue withType(ComplexType type) {
        return new TrackedValue(type, this.baseDepth, this.relevantLoadsByDepth);
    }

    public TrackedValue withLoad(int load) {
        if (this.baseDepth == 0) {
            BitSet baseLoads = this.relevantLoadsByDepth[0];
            if (baseLoads.get(load)) {
                return this;
            }
            BitSet[] newRelevantLoads = this.relevantLoadsByDepth.clone();
            (newRelevantLoads[0] = (BitSet) baseLoads.clone()).set(load);
            return new TrackedValue(this.type, this.baseDepth, newRelevantLoads);
        }
        BitSet[] newRelevantLoads = new BitSet[this.relevantLoadsByDepth.length + this.baseDepth];
        (newRelevantLoads[0] = new BitSet()).set(load);
        System.arraycopy(this.relevantLoadsByDepth, 0, newRelevantLoads, this.baseDepth, this.relevantLoadsByDepth.length);
        return new TrackedValue(this.type, 0, newRelevantLoads);
    }

    public TrackedValue elementValue() {
        return new TrackedValue(this.type.getElementType(), this.baseDepth + 1, this.relevantLoadsByDepth);
    }

    public static TrackedValue union(TrackedValue left, TrackedValue right) {
        if (left.baseDepth > right.baseDepth) {
            TrackedValue temp = right;
            right = left;
            left = temp;
        }
        // Left base depth <= right base depth
        int newBaseDepth = left.baseDepth;
        int offset = right.baseDepth - newBaseDepth;
        int leftEnd = left.relevantLoadsByDepth.length;
        int rightEnd = right.relevantLoadsByDepth.length + offset;
        BitSet[] newRelevantLoads = new BitSet[Math.max(leftEnd, rightEnd)];
        System.arraycopy(
                left.relevantLoadsByDepth,
                0,
                newRelevantLoads,
                0,
                Math.min(offset, left.relevantLoadsByDepth.length)
        );

        if (leftEnd > rightEnd) {
            System.arraycopy(
                    left.relevantLoadsByDepth,
                    rightEnd,
                    newRelevantLoads,
                    rightEnd,
                    leftEnd - rightEnd
            );
        } else if (rightEnd > leftEnd) {
            System.arraycopy(
                    right.relevantLoadsByDepth,
                    Math.max(leftEnd - offset, 0),
                    newRelevantLoads,
                    Math.max(leftEnd, offset),
                    Math.min(rightEnd - leftEnd, right.relevantLoadsByDepth.length)
            );
        }

        for (int extraDepth = offset; extraDepth < Math.min(leftEnd, rightEnd); extraDepth++) {
            BitSet leftSet = left.relevantLoadsByDepth[extraDepth];
            BitSet rightSet = right.relevantLoadsByDepth[extraDepth - offset];
            BitSet combinedSet;
            if (leftSet == null || leftSet == rightSet) {
                combinedSet = rightSet;
            } else if (rightSet == null) {
                combinedSet = leftSet;
            } else {
                combinedSet = (BitSet) leftSet.clone();
                combinedSet.or(rightSet);
            }
            newRelevantLoads[extraDepth] = combinedSet;
        }

        return new TrackedValue(ComplexType.getCommonSupertype(left.getType(), right.getType().arrayType(offset)), newBaseDepth, newRelevantLoads);
    }

    @Override
    public boolean equals(Object o) {
        if (o == this) return true;
        if (!(o instanceof TrackedValue)) return false;
        TrackedValue that = (TrackedValue) o;
        return this.baseDepth == that.baseDepth && Arrays.equals(this.relevantLoadsByDepth, that.relevantLoadsByDepth);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.baseDepth, Arrays.hashCode(this.relevantLoadsByDepth));
    }

    public void requireArrayType(IntFunction<TypeConstraints> loadLookup) {
        this.forEachRelevantLoad((loadIndex, arrayDepth) -> {
            loadLookup.apply(loadIndex).requireArrayType(arrayDepth + 1);
        });
    }

    public void requireSmallArrayType(IntFunction<TypeConstraints> loadLookup) {
        this.forEachRelevantLoad((loadIndex, arrayDepth) -> {
            loadLookup.apply(loadIndex).requireSmallArrayType(arrayDepth + 1);
        });
    }

    public void requireSubtype(ComplexType expected, IntFunction<TypeConstraints> loadLookup) {
        for (Type bound : expected.getBounds()) {
            this.requireSubtype(bound, loadLookup);
        }
    }

    public void requireSubtype(Type expected, IntFunction<TypeConstraints> loadLookup) {
        String expectedDesc = expected.getDescriptor();
        Type[] typesByDepth = new Type[this.relevantLoadsByDepth.length];
        StringBuilder typeBuilder = new StringBuilder(
                this.baseDepth + this.relevantLoadsByDepth.length - 1 + expectedDesc.length()
        );
        for (int i = 0; i < this.baseDepth; i++) {
            typeBuilder.append('[');
        }
        typeBuilder.append(expectedDesc);
        typesByDepth[0] = Type.getType(typeBuilder.toString());
        for (int i = 1; i < typesByDepth.length; i++) {
            typeBuilder.insert(0, '[');
            typesByDepth[i] = Type.getType(typeBuilder.toString());
        }
        this.forEachRelevantLoad((loadIndex, arrayDepth) -> {
            loadLookup.apply(loadIndex).requireSubtype(typesByDepth[arrayDepth - this.baseDepth]);
        });
    }

    public void requireSubtypeOfElementType(TrackedValue arrayValue, IntFunction<TypeConstraints> loadLookup) {
        this.forEachRelevantLoad((loadIndex, arrayDepth) -> {
            TypeConstraints constraints = loadLookup.apply(loadIndex);
            arrayValue.forEachRelevantLoad((arrayLoadIndex, outerArrayDepth) -> {
                constraints.requireSubtypeOfElementType(loadLookup.apply(arrayLoadIndex), outerArrayDepth + 1 - arrayDepth);
            });
        });
    }

    private void forEachRelevantLoad(LoadConsumer consumer) {
        for (int i = 0; i < this.relevantLoadsByDepth.length; i++) {
            BitSet set = this.relevantLoadsByDepth[i];
            if (set == null) {
                continue;
            }
            for (int j = set.nextSetBit(0); j >= 0; j = set.nextSetBit(j + 1)) {
                consumer.accept(j, i + this.baseDepth);
            }
        }
    }

    public interface LoadConsumer {
        void accept(int loadIndex, int arrayDepth);
    }
}
