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

import com.hbm.capability.port.ItemPort;
import com.hbm.inventory.SlotCapacity;
import java.util.Arrays;
import java.util.IdentityHashMap;
import net.minecraft.core.Direction;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

public final class MachineItemHandler implements ResourceHandler<ItemResource> {
    private static final int NULL_SIDE = 6;

    private static final ResourceHandler<ItemResource> DEAD =
            new ResourceHandler<>() {
                @Override
                public int size() {
                    return 0;
                }

                @Override
                public ItemResource getResource(int index) {
                    return ItemResource.EMPTY;
                }

                @Override
                public long getAmountAsLong(int index) {
                    return 0;
                }

                @Override
                public long getCapacityAsLong(int index, ItemResource resource) {
                    return 0;
                }

                @Override
                public boolean isValid(int index, ItemResource resource) {
                    return false;
                }

                @Override
                public int insert(
                        int index,
                        ItemResource resource,
                        int amount,
                        TransactionContext transaction) {
                    return 0;
                }

                @Override
                public int extract(
                        int index,
                        ItemResource resource,
                        int amount,
                        TransactionContext transaction) {
                    return 0;
                }
            };

    private ResourceHandler<ItemResource> view = DEAD;

    private MachineItemHandler() {}

    public static MachineItemHandler of(BlockEntity machine, @Nullable Direction side) {
        return Faces.of(machine).issue(machine, side, null);
    }

    public static MachineItemHandler of(
            BlockEntity machine, @Nullable Direction side, ItemPort access) {
        return Faces.of(machine).issue(machine, side, access);
    }

    private ResourceHandler<ItemResource> open() {
        return view instanceof Face face
                        && !NtmCapabilities.itemsAvailable((BlockEntity) face.inventory)
                ? DEAD
                : view;
    }

    @Override
    public int size() {
        return view.size();
    }

    @Override
    public ItemResource getResource(int index) {
        return open().getResource(index);
    }

    @Override
    public long getAmountAsLong(int index) {
        return open().getAmountAsLong(index);
    }

    @Override
    public long getCapacityAsLong(int index, ItemResource resource) {
        return open().getCapacityAsLong(index, resource);
    }

    @Override
    public boolean isValid(int index, ItemResource resource) {
        return open().isValid(index, resource);
    }

    @Override
    public int insert(
            int index, ItemResource resource, int amount, TransactionContext transaction) {
        return open().insert(index, resource, amount, transaction);
    }

    @Override
    public int extract(
            int index, ItemResource resource, int amount, TransactionContext transaction) {
        return open().extract(index, resource, amount, transaction);
    }

    private static final class Face implements ResourceHandler<ItemResource> {
        final MachineItemHandler handler = new MachineItemHandler();
        final @Nullable Direction side;
        final @Nullable ItemPort access;
        final WorldlyContainer inventory;
        final ResourceHandler<ItemResource> core;
        final boolean[] accessible;

        Face(BlockEntity machine, @Nullable Direction side, @Nullable ItemPort access) {
            this.side = side;
            this.access = access;
            this.inventory = (WorldlyContainer) machine;
            this.core = VanillaContainerWrapper.of(inventory);
            var n = inventory.getContainerSize();
            this.accessible = new boolean[n];
            int[] slots =
                    access != null
                            ? access.slots()
                            : side == null ? null : inventory.getSlotsForFace(side);
            if (slots == null) {
                Arrays.fill(accessible, true);
            } else {
                for (int slot : slots) {
                    if (slot >= 0 && slot < n) accessible[slot] = true;
                }
            }
        }

        @Override
        public int size() {
            return accessible.length;
        }

        @Override
        public ItemResource getResource(int index) {
            return core.getResource(index);
        }

        @Override
        public long getAmountAsLong(int index) {
            return core.getAmountAsLong(index);
        }

        @Override
        public long getCapacityAsLong(int index, ItemResource resource) {
            long capacity = core.getCapacityAsLong(index, resource);
            return inventory instanceof SlotCapacity limit && !resource.isEmpty()
                    ? Math.min(capacity, limit.slotCapacity(index, resource.toStack()))
                    : capacity;
        }

        @Override
        public boolean isValid(int index, ItemResource resource) {
            return core.isValid(index, resource);
        }

        @Override
        public int insert(
                int index, ItemResource resource, int amount, TransactionContext transaction) {
            if (amount == 0 || !accessible[index]) return 0;
            var offered = resource.toStack(amount);
            int room = SlotCapacity.room(inventory, index, offered);
            if (room == 0) return 0;
            if (room < amount) offered.setCount(room);
            return ItemPort.mayInsert(inventory, access, index, offered, side)
                    ? core.insert(index, resource, Math.min(amount, room), transaction)
                    : 0;
        }

        @Override
        public int extract(
                int index, ItemResource resource, int amount, TransactionContext transaction) {
            if (!accessible[index]) return 0;
            return ItemPort.mayExtract(inventory, access, index, side)
                    ? core.extract(index, resource, amount, transaction)
                    : 0;
        }
    }

    private static final class Faces implements Binding {
        private final Face[] plain = new Face[NULL_SIDE + 1];
        private final IdentityHashMap<ItemPort, Face[]> ported = new IdentityHashMap<>(2);
        private boolean severed;

        static Faces of(BlockEntity machine) {
            var bridges = ForeignBridges.of(machine);
            if (bridges.items() instanceof Faces held) return held;
            var created = new Faces();
            bridges.items(created);
            return created;
        }

        MachineItemHandler issue(
                BlockEntity machine, @Nullable Direction side, @Nullable ItemPort access) {
            var row =
                    access == null
                            ? plain
                            : ported.computeIfAbsent(
                                    access, _ -> new Face[NULL_SIDE + 1]);
            int index = side == null ? NULL_SIDE : side.ordinal();
            var face = row[index];
            if (face == null) {
                row[index] = face = new Face(machine, side, access);
                if (!severed) face.handler.view = face;
            }
            return face.handler;
        }

        @Override
        public void sever() {
            severed = true;
            turn(false);
        }

        @Override
        public void rearm(BlockEntity be) {
            severed = false;
            turn(true);
        }

        private void turn(boolean live) {
            turn(plain, live);
            for (Face[] row : ported.values()) turn(row, live);
        }

        private static void turn(Face[] row, boolean live) {
            for (Face face : row) {
                if (face != null) face.handler.view = live ? face : DEAD;
            }
        }
    }
}
