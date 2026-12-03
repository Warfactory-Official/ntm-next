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

import com.hbm.api.fluidmk2.FluidCaps;
import com.hbm.api.fluidmk2.FluidFace;
import com.hbm.api.fluidmk2.FluidHandler;
import com.hbm.capability.Binding;
import com.hbm.capability.ForeignBridges;
import com.hbm.capability.ForeignFluidStaging;
import com.hbm.inventory.fluid.tank.FluidTankAccess;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

public final class FabricFluidOutbound {

    private static final long DROPLETS_PER_MB = 81L;

    private FabricFluidOutbound() {}

    public static void register(List<Supplier<? extends Block>> blocks) {
        if (blocks.isEmpty()) return;
        Caps.registerForBlocks(
                FluidStorage.SIDED,
                (level, pos, state, be, side) -> faceAt(level, pos, side),
                blocks.stream().map(Supplier::get).toArray(Block[]::new));
    }

    private static @Nullable Storage<FluidVariant> faceAt(
            Level level, BlockPos pos, @Nullable Direction side) {
        if (side == null) return null;
        FluidHandler machine = resolve(FluidCaps.RECEIVER, level, pos, side, null);
        if (machine == null) machine = resolve(FluidCaps.PROVIDER, level, pos, side, null);
        if (machine == null) return null;
        if (ForeignFluidStaging.tanksOf(machine).tankCount() == 0) return null;
        BlockEntity owner = ForeignFluidStaging.ownerOf(level, pos, side, machine);
        if (owner == null) return null;
        return Staging.of(owner, machine).face(pos, side);
    }

    private static @Nullable FluidHandler resolve(
            BlockApiLookup<FluidHandler, FluidFace> token,
            Level level,
            BlockPos pos,
            Direction side,
            @Nullable Fluid fluid) {
        return token.find(level, pos, FluidFace.of(side, fluid));
    }

    private interface Backing {

        boolean supports(
                BlockPos pos, Direction side, BlockApiLookup<FluidHandler, FluidFace> token);

        long move(
                BlockPos pos,
                Direction side,
                Fluid fluid,
                DataComponentPatch components,
                long budgetMb,
                TransactionContext transaction,
                boolean in);

        long extract(
                BlockPos pos,
                Direction side,
                int index,
                Fluid fluid,
                DataComponentPatch components,
                long budgetMb,
                TransactionContext transaction);

        int tankCount();

        FluidVariant resource(int index);

        long amountMb(int index);

        long capacityMb(int index);
    }

    private enum Severed implements Backing {
        BACKING;

        @Override
        public boolean supports(
                BlockPos pos, Direction side, BlockApiLookup<FluidHandler, FluidFace> token) {
            return false;
        }

        @Override
        public long move(
                BlockPos pos,
                Direction side,
                Fluid fluid,
                DataComponentPatch components,
                long budgetMb,
                TransactionContext transaction,
                boolean in) {
            return 0L;
        }

        @Override
        public long extract(
                BlockPos pos,
                Direction side,
                int index,
                Fluid fluid,
                DataComponentPatch components,
                long budgetMb,
                TransactionContext transaction) {
            return 0L;
        }

        @Override
        public int tankCount() {
            return 0;
        }

        @Override
        public FluidVariant resource(int index) {
            return FluidVariant.blank();
        }

        @Override
        public long amountMb(int index) {
            return 0L;
        }

        @Override
        public long capacityMb(int index) {
            return 0L;
        }
    }

    private static final class Staging extends SnapshotParticipant<ForeignFluidStaging.Saved>
            implements Backing, Binding {

        private final BlockEntity be;
        private final FluidHandler machine;
        private final ForeignFluidStaging staging;
        private final Long2ObjectOpenHashMap<Face[]> faces;
        private Backing state = this;

        private Staging(
                BlockEntity be,
                FluidHandler machine,
                int tanks,
                Long2ObjectOpenHashMap<Face[]> faces) {
            this.be = be;
            this.machine = machine;
            this.staging = new ForeignFluidStaging(machine, be, tanks);
            this.faces = faces;
            point(this);
        }

        static Staging of(BlockEntity be, FluidHandler machine) {
            ForeignBridges bridges = ForeignBridges.of(be);
            int tanks = FluidTankAccess.of(machine).tankCount();
            Staging held = bridges.fluid(machine) instanceof Staging found ? found : null;
            if (held != null && held.staging.tanks() == tanks) return held;
            var staging =
                    new Staging(
                            be,
                            machine,
                            tanks,
                            held == null ? new Long2ObjectOpenHashMap<>() : held.faces);
            bridges.fluid(machine, staging);
            return staging;
        }

        Face face(BlockPos pos, Direction side) {
            Face[] bySide =
                    faces.computeIfAbsent(pos.asLong(), _ -> new Face[6]);
            Face face = bySide[side.ordinal()];
            if (face == null)
                bySide[side.ordinal()] = face = new Face(state, pos.immutable(), side);
            return face;
        }

        @Override
        public void sever() {
            point(Severed.BACKING);
        }

        @Override
        public void rearm(BlockEntity be) {
            point(this);
        }

        private void point(Backing backing) {
            state = backing;
            for (Face[] bySide : faces.values()) {
                for (Face face : bySide) {
                    if (face != null) face.backing = backing;
                }
            }
        }

        private @Nullable FluidHandler half(
                BlockApiLookup<FluidHandler, FluidFace> token,
                BlockPos pos,
                Direction side,
                @Nullable Fluid fluid) {
            return resolve(token, be.getLevel(), pos, side, fluid);
        }

        private boolean addresses(FluidTankAccess tanks, int index) {
            return index < tanks.tankCount() && tanks.tankCount() == staging.tanks();
        }

        @Override
        public boolean supports(
                BlockPos pos, Direction side, BlockApiLookup<FluidHandler, FluidFace> token) {
            return half(token, pos, side, null) != null;
        }

        @Override
        public long move(
                BlockPos pos,
                Direction side,
                Fluid fluid,
                DataComponentPatch components,
                long budgetMb,
                TransactionContext transaction,
                boolean in) {
            FluidHandler half =
                    half(in ? FluidCaps.RECEIVER : FluidCaps.PROVIDER, pos, side, fluid);
            if (half == null) return 0L;
            FluidTankAccess tanks = FluidTankAccess.of(machine);
            if (tanks.tankCount() != staging.tanks()) return 0L;
            updateSnapshots(transaction);
            long moved = 0L;
            for (int i = 0; i < tanks.tankCount() && budgetMb > 0L; i++) {
                long step =
                        in
                                ? staging.stageInsert(half, tanks, i, fluid, components, budgetMb)
                                : staging.stageExtract(half, tanks, i, fluid, components, budgetMb);
                moved += step;
                budgetMb -= step;
            }
            return moved;
        }

        @Override
        public long extract(
                BlockPos pos,
                Direction side,
                int index,
                Fluid fluid,
                DataComponentPatch components,
                long budgetMb,
                TransactionContext transaction) {
            FluidTankAccess tanks = FluidTankAccess.of(machine);
            if (!addresses(tanks, index)) return 0L;
            FluidHandler provider = half(FluidCaps.PROVIDER, pos, side, fluid);
            if (provider == null) return 0L;
            updateSnapshots(transaction);
            return staging.stageExtract(provider, tanks, index, fluid, components, budgetMb);
        }

        @Override
        public int tankCount() {
            return FluidTankAccess.of(machine).tankCount();
        }

        @Override
        public FluidVariant resource(int index) {
            FluidTankAccess tanks = FluidTankAccess.of(machine);
            if (!addresses(tanks, index)) return FluidVariant.blank();
            Fluid fluid = staging.resource(tanks, index);
            return fluid.isSame(Fluids.EMPTY)
                    ? FluidVariant.blank()
                    : FluidVariant.of(fluid, staging.components(tanks, index));
        }

        @Override
        public long amountMb(int index) {
            FluidTankAccess tanks = FluidTankAccess.of(machine);
            return addresses(tanks, index) ? staging.amountMb(tanks, index) : 0L;
        }

        @Override
        public long capacityMb(int index) {
            FluidTankAccess tanks = FluidTankAccess.of(machine);
            return addresses(tanks, index) ? staging.capacityMb(tanks, index) : 0L;
        }

        @Override
        protected ForeignFluidStaging.Saved createSnapshot() {
            return staging.save();
        }

        @Override
        protected void readSnapshot(ForeignFluidStaging.Saved snapshot) {
            staging.restore(snapshot);
        }

        @Override
        protected void onFinalCommit() {
            staging.commit();
        }
    }

    private static final class Face implements Storage<FluidVariant> {

        private Backing backing;
        private final BlockPos pos;
        private final Direction side;
        private final List<StorageView<FluidVariant>> views = new ArrayList<>();

        Face(Backing backing, BlockPos pos, Direction side) {
            this.backing = backing;
            this.pos = pos;
            this.side = side;
        }

        @Override
        public boolean supportsInsertion() {
            return backing.supports(pos, side, FluidCaps.RECEIVER);
        }

        @Override
        public boolean supportsExtraction() {
            return backing.supports(pos, side, FluidCaps.PROVIDER);
        }

        @Override
        public long insert(FluidVariant resource, long maxAmount, TransactionContext transaction) {
            return move(resource, maxAmount, transaction, true);
        }

        @Override
        public long extract(FluidVariant resource, long maxAmount, TransactionContext transaction) {
            return move(resource, maxAmount, transaction, false);
        }

        private long move(
                FluidVariant resource, long maxAmount, TransactionContext transaction, boolean in) {
            if (resource.isBlank() || maxAmount < DROPLETS_PER_MB) return 0L;
            return backing.move(
                            pos,
                            side,
                            resource.getFluid(),
                            resource.getComponentsPatch(),
                            maxAmount / DROPLETS_PER_MB,
                            transaction,
                            in)
                    * DROPLETS_PER_MB;
        }

        @Override
        public Iterator<StorageView<FluidVariant>> iterator() {
            int tanks = backing.tankCount();
            while (views.size() < tanks) views.add(new TankView(this, views.size()));
            return views.subList(0, Math.min(tanks, views.size())).iterator();
        }
    }

    private record TankView(Face face, int index) implements StorageView<FluidVariant> {

        @Override
        public long extract(FluidVariant resource, long maxAmount, TransactionContext transaction) {
            if (resource.isBlank() || maxAmount < DROPLETS_PER_MB) return 0L;
            return face.backing.extract(
                            face.pos,
                            face.side,
                            index,
                            resource.getFluid(),
                            resource.getComponentsPatch(),
                            maxAmount / DROPLETS_PER_MB,
                            transaction)
                    * DROPLETS_PER_MB;
        }

        @Override
        public boolean isResourceBlank() {
            return getResource().isBlank();
        }

        @Override
        public FluidVariant getResource() {
            return face.backing.resource(index);
        }

        @Override
        public long getAmount() {
            return face.backing.amountMb(index) * DROPLETS_PER_MB;
        }

        @Override
        public long getCapacity() {
            return face.backing.capacityMb(index) * DROPLETS_PER_MB;
        }
    }
}
