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

package com.hbm.platform;

import com.hbm.capability.Binding;
import com.hbm.capability.ForeignBridges;
import com.hbm.capability.NtmCapabilities;
import com.hbm.capability.port.CapabilityPortProvider;
import com.hbm.capability.port.ItemPort;
import com.hbm.inventory.SlotCapacity;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.transfer.v1.item.ContainerStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.base.CombinedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

public final class FabricItemOutbound {

    private FabricItemOutbound() {}

    public static void register(
            List<Supplier<? extends BlockEntityType<?>>> types,
            List<Supplier<? extends Block>> cells) {
        Map<Block, BlockEntityType<?>> coreTypes = new IdentityHashMap<>();
        for (Supplier<? extends BlockEntityType<?>> type : types) {
            for (Block block : type.get().validBlocks) coreTypes.put(block, type.get());
        }
        Set<Block> cellBlocks = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Supplier<? extends Block> block : cells) cellBlocks.add(block.get());
        for (Supplier<? extends BlockEntityType<?>> typeSupplier : types) {
            BlockEntityType<?> type = typeSupplier.get();
            Block[] coreOnly =
                    type.validBlocks.stream()
                            .filter(block -> !cellBlocks.contains(block))
                            .toArray(Block[]::new);
            if (coreOnly.length == 0) continue;
            Caps.registerForBlocks(
                    ItemStorage.SIDED,
                    (level, pos, state, be, side) -> core(type, be, side),
                    coreOnly);
        }
        for (Supplier<? extends Block> blockSupplier : cells) {
            BlockEntityType<?> type = coreTypes.get(blockSupplier.get());
            Caps.registerForBlocks(
                    ItemStorage.SIDED,
                    (level, pos, state, be, side) -> {
                        Storage<ItemVariant> core = type == null ? null : core(type, be, side);
                        return core != null ? core : cell(level, pos, state, side);
                    },
                    blockSupplier.get());
        }
    }

    private static @Nullable Storage<ItemVariant> core(
            BlockEntityType<?> type, @Nullable BlockEntity be, @Nullable Direction side) {
        if (be == null || be.getType() != type || !(be instanceof WorldlyContainer)) return null;
        return NtmCapabilities.itemsAvailable(be)
                ? Faces.of(be).face(be, null, NtmCapabilities.itemAutomationSide(be, side))
                : Storage.empty();
    }

    private static @Nullable Face cell(
            Level level, BlockPos pos, BlockState state, @Nullable Direction side) {
        if (side == null) return null;
        BlockEntity owner = NtmCapabilities.itemOwnerAt(level, pos, state, side);
        if (!(owner instanceof WorldlyContainer)) return null;
        if (owner instanceof CapabilityPortProvider host) {
            ItemPort access = host.itemAccess(pos, side);
            if (access != null)
                return access.isEmpty() ? null : Faces.of(owner).face(owner, access, side);
        }
        return Faces.of(owner).face(owner, null, side);
    }

    private static final class Faces implements Binding {

        private static final Direction[] SIDES = Direction.values();
        private static final int NULL_SIDE = SIDES.length;

        private final Face[] plain = new Face[NULL_SIDE + 1];
        private final IdentityHashMap<ItemPort, Face[]> ported = new IdentityHashMap<>(2);
        private boolean severed;

        static Faces of(BlockEntity be) {
            ForeignBridges bridges = ForeignBridges.of(be);
            if (bridges.items() instanceof Faces held) return held;
            var faces = new Faces();
            bridges.items(faces);
            return faces;
        }

        Face face(BlockEntity be, @Nullable ItemPort access, @Nullable Direction side) {
            Face[] bySide =
                    access == null
                            ? plain
                            : ported.computeIfAbsent(
                                    access, _ -> new Face[NULL_SIDE + 1]);
            int index = side == null ? NULL_SIDE : side.ordinal();
            Face face = bySide[index];
            if (face == null) bySide[index] = face = new Face();
            if (!severed) face.serve((WorldlyContainer) be, access, side);
            return face;
        }

        @Override
        public void sever() {
            severed = true;
            turn(null);
        }

        @Override
        public void rearm(BlockEntity be) {
            severed = false;
            turn((WorldlyContainer) be);
        }

        private void turn(@Nullable WorldlyContainer inventory) {
            turn(plain, inventory, null);
            for (Map.Entry<ItemPort, Face[]> entry : ported.entrySet()) {
                turn(entry.getValue(), inventory, entry.getKey());
            }
        }

        private static void turn(
                Face[] bySide, @Nullable WorldlyContainer inventory, @Nullable ItemPort access) {
            for (int i = 0; i < bySide.length; i++) {
                Face face = bySide[i];
                if (face == null) continue;
                if (inventory == null) face.sever();
                else face.serve(inventory, access, i == NULL_SIDE ? null : SIDES[i]);
            }
        }
    }

    private static final class Face
            extends CombinedStorage<ItemVariant, SingleSlotStorage<ItemVariant>>
            implements SlottedStorage<ItemVariant> {

        private int @Nullable [] reach;

        Face() {
            super(List.of());
        }

        void serve(
                WorldlyContainer inventory, @Nullable ItemPort access, @Nullable Direction side) {
            int[] reach =
                    access != null
                            ? access.slots()
                            : side != null ? inventory.getSlotsForFace(side) : null;
            int count = reach != null ? reach.length : inventory.getContainerSize();
            if (count == parts.size() && Arrays.equals(reach, this.reach)) return;
            this.reach = reach;
            SlottedStorage<ItemVariant> backing = ContainerStorage.of(inventory, null);
            List<SingleSlotStorage<ItemVariant>> slots = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                int index = reach != null ? reach[i] : i;
                slots.add(new Slot(backing.getSlot(index), inventory, access, side, index));
            }
            parts = slots;
        }

        void sever() {
            parts = List.of();
        }

        @Override
        public int getSlotCount() {
            return parts.size();
        }

        @Override
        public SingleSlotStorage<ItemVariant> getSlot(int slot) {
            return parts.get(slot);
        }
    }

    private record Slot(
            SingleSlotStorage<ItemVariant> backing,
            WorldlyContainer inventory,
            @Nullable ItemPort access,
            @Nullable Direction side,
            int index)
            implements SingleSlotStorage<ItemVariant> {

        @Override
        public long insert(ItemVariant resource, long maxAmount, TransactionContext transaction) {
            if (maxAmount == 0) return 0;
            var offered = resource.toStack((int) Math.min(maxAmount, Integer.MAX_VALUE));
            int room = SlotCapacity.room(inventory, index, offered);
            if (room == 0) return 0;
            if (room < offered.getCount()) offered.setCount(room);
            return ItemPort.mayInsert(inventory, access, index, offered, side)
                    ? backing.insert(resource, Math.min(maxAmount, room), transaction)
                    : 0;
        }

        @Override
        public long extract(ItemVariant resource, long maxAmount, TransactionContext transaction) {
            return ItemPort.mayExtract(inventory, access, index, side)
                    ? backing.extract(resource, maxAmount, transaction)
                    : 0;
        }

        @Override
        public boolean isResourceBlank() {
            return backing.isResourceBlank();
        }

        @Override
        public ItemVariant getResource() {
            return backing.getResource();
        }

        @Override
        public long getAmount() {
            return backing.getAmount();
        }

        @Override
        public long getCapacity() {
            long capacity = backing.getCapacity();
            return inventory instanceof SlotCapacity limit && !backing.isResourceBlank()
                    ? Math.min(capacity, limit.slotCapacity(index, backing.getResource().toStack()))
                    : capacity;
        }

        @Override
        public StorageView<ItemVariant> getUnderlyingView() {
            return backing.getUnderlyingView();
        }
    }
}
