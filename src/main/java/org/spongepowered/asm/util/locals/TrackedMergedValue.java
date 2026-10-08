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

import org.objectweb.asm.Type;

public class TrackedMergedValue extends TrackedLocalValue {
    private final TrackedValue a;
    private final TrackedValue b;
    private Type solvedType;

    public TrackedMergedValue(TrackedValue a, TrackedValue b) {
        this.a = a;
        this.b = b;
    }

    @Override
    protected Type solveImpl() {
        Type a = this.a.solve();
        Type b = this.b.solve();
        if (a.equals(b))
    }

    @Override
    public void requireArrayType() {
        a.requireArrayType();
        b.requireArrayType();
    }

    @Override
    public void requireSmallArrayType() {
        a.requireSmallArrayType();
        b.requireSmallArrayType();
    }

    @Override
    public void requireSubtype(Type expected) {
        a.requireSubtype(expected);
        b.requireSubtype(expected);
    }

    @Override
    public void requireSubtypeOfElementType(TrackedValue arrayValue) {
        a.requireSubtypeOfElementType(arrayValue);
        b.requireSubtypeOfElementType(arrayValue);
    }
}
