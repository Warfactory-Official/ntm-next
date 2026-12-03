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

package com.hbm.integration.ae2;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import com.hbm.capability.Binding;
import com.hbm.capability.ForeignBridges;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class PhysicalOwner implements Binding {

    private final Function<BlockEntity, Store> live;
    Store store;

    private PhysicalOwner(BlockEntity be, Function<BlockEntity, Store> live) {
        this.live = live;
        this.store = live.apply(be);
    }

    static PhysicalOwner of(BlockEntity be, Function<BlockEntity, Store> live) {
        var bridges = ForeignBridges.of(be);
        var issued = bridges.bindings();
        if (issued != null) {
            for (int i = issued.size() - 1; i >= 0; i--) {
                if (issued.get(i) instanceof PhysicalOwner known) return known;
            }
        }
        var made = new PhysicalOwner(be, live);
        bridges.bind(made);
        return made;
    }

    @Override
    public void sever() {
        store = Store.DEAD;
    }

    @Override
    public void rearm(BlockEntity be) {
        store = live.apply(be);
    }

    abstract static class Store {

        static final Store DEAD =
                new Store() {
                    @Override
                    long insert(AEKey what, long amount, boolean modulate) {
                        return 0;
                    }

                    @Override
                    long extract(AEKey what, long amount, boolean modulate) {
                        return 0;
                    }

                    @Override
                    void list(OwnedMEStorage view, KeyCounter out) {}

                    @Override
                    Component description() {
                        return Component.empty();
                    }

                    @Override
                    void project(KeyCounter out, PhysicalOwner owner, AEKey what, long amount) {}
                };

        boolean preferred(AEKey what) {
            return false;
        }

        abstract long insert(AEKey what, long amount, boolean modulate);

        abstract long extract(AEKey what, long amount, boolean modulate);

        abstract void list(OwnedMEStorage view, KeyCounter out);

        abstract Component description();

        void project(KeyCounter out, PhysicalOwner owner, AEKey what, long amount) {
            AE2StorageQueries.record(out, owner, what, amount);
        }
    }
}
