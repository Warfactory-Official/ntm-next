/*
 * SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
 * SPDX-License-Identifier: Apache-2.0
 *
 * Copyright (C) 2026 movblock. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * You may not use this file under the Apache License except in
 * compliance with that License. You may obtain a copy at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the Apache License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the Apache License for the specific language governing permissions
 * and limitations under the License.
 */

package com.hbm.capability;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

public final class ForeignBridges {

    private @Nullable IdentityHashMap<Object, Object> fluid;
    private @Nullable IdentityHashMap<Object, Object> energy;
    private @Nullable Object items;
    private @Nullable ArrayList<Binding> bindings;
    private boolean severed;

    public static ForeignBridges of(BlockEntity be) {
        return ((com.hbm.interfaces.injected.ForeignBridgeHost) (be)).hbm$bridges();
    }

    public @Nullable Object fluid(Object handler) {
        return fluid == null ? null : fluid.get(handler);
    }

    public void fluid(Object handler, Object staging) {
        if (fluid == null) fluid = new IdentityHashMap<>(2);
        fluid.put(handler, issued(staging));
    }

    public @Nullable Object energy(Object handler) {
        return energy == null ? null : energy.get(handler);
    }

    public void energy(Object handler, Object staging) {
        if (energy == null) energy = new IdentityHashMap<>(2);
        energy.put(handler, issued(staging));
    }

    public @Nullable Object items() {
        return items;
    }

    public void items(Object state) {
        items = issued(state);
    }

    public void bind(Binding binding) {
        if (bindings == null) bindings = new ArrayList<>(2);
        bindings.add(issued(binding));
    }

    public void unbind(Binding binding) {
        for (int i = bindings.size() - 1; i >= 0; i--) {
            if (bindings.get(i) == binding) {
                bindings.remove(i);
                return;
            }
        }
    }

    public @Nullable ArrayList<Binding> bindings() {
        return bindings;
    }

    public void sever() {
        if (severed) return;
        severed = true;
        each(null);
    }

    public void rearm(BlockEntity be) {
        if (!severed) return;
        severed = false;
        each(be);
    }

    private <T> T issued(T value) {
        if (severed && value instanceof Binding binding) binding.sever();
        return value;
    }

    private void each(@Nullable BlockEntity be) {
        if (fluid != null) for (Object held : fluid.values()) turn(held, be);
        if (energy != null) for (Object held : energy.values()) turn(held, be);
        if (items != null) turn(items, be);
        if (bindings != null)
            for (int i = bindings.size() - 1; i >= 0; i--) turn(bindings.get(i), be);
    }

    private static void turn(Object held, @Nullable BlockEntity be) {
        if (!(held instanceof Binding binding)) return;
        if (be == null) binding.sever();
        else binding.rearm(be);
    }
}
