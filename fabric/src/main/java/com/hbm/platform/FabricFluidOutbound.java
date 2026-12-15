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
import com.hbm.capability.NtmCapabilities.CapRole;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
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
    private static final long DROPLETS_PER_MB = FluidConstants.BUCKET / 1000;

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
        CapRole role = CapRole.FLUID_IN;
        FluidHandler machine = FluidCaps.RECEIVER.find(level, pos, FluidFace.any(side));
        if (machine == null) {
            role = CapRole.FLUID_OUT;
            machine = FluidCaps.PROVIDER.find(level, pos, FluidFace.any(side));
        }
        if (machine == null) return null;
        BlockEntity owner = ForeignFluidStaging.ownerOf(level, pos, side, machine, role);
        if (owner == null || !ForeignFluidStaging.hasTanks(machine)) return null;
        return Staging.of(owner).face(pos, side);
    }

    private interface Backing {

        boolean supports(boolean in);

        long move(
                Fluid fluid,
                DataComponentPatch components,
                long budgetMb,
                TransactionContext transaction,
                boolean in);

        long extract(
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
        public boolean supports(boolean in) {
            return false;
        }

        @Override
        public long move(
                Fluid fluid,
                DataComponentPatch components,
                long budgetMb,
                TransactionContext transaction,
                boolean in) {
            return 0L;
        }

        @Override
        public long extract(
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
            implements Binding {
        private final ForeignFluidStaging staging;
        private final Long2ObjectOpenHashMap<Live[]> faces = new Long2ObjectOpenHashMap<>();
        private boolean severed;

        private Staging(BlockEntity be) {
            staging = new ForeignFluidStaging(be);
        }

        static Staging of(BlockEntity be) {
            ForeignBridges bridges = ForeignBridges.of(be);
            if (bridges.fluid(be) instanceof Staging held) return held;
            Staging staging = new Staging(be);
            bridges.fluid(be, staging);
            return staging;
        }

        Face face(BlockPos pos, Direction side) {
            Live[] bySide =
                    faces.computeIfAbsent(pos.asLong(), _ -> new Live[6]);
            Live live = bySide[side.ordinal()];
            if (live == null) {
                bySide[side.ordinal()] = live = new Live(this, staging.view(pos, side));
                if (!severed) live.face.backing = live;
            }
            return live.face;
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

        private void turn(boolean armed) {
            for (Live[] bySide : faces.values()) {
                for (Live live : bySide) {
                    if (live != null) live.face.backing = armed ? live : Severed.BACKING;
                }
            }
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

    private static final class Live implements Backing {
        final Face face = new Face();
        private final Staging owner;
        private final ForeignFluidStaging.FaceView view;

        Live(Staging owner, ForeignFluidStaging.FaceView view) {
            this.owner = owner;
            this.view = view;
        }

        @Override
        public boolean supports(boolean in) {
            return (in ? view.receiver() : view.provider()) != null;
        }

        @Override
        public long move(
                Fluid fluid,
                DataComponentPatch components,
                long budgetMb,
                TransactionContext transaction,
                boolean in) {
            FluidHandler half = view.half(in, fluid);
            if (half == null) return 0L;
            owner.updateSnapshots(transaction);
            long moved = 0;
            for (int i = 0; i < view.tankCount() && budgetMb > 0; i++) {
                long step =
                        in
                                ? owner.staging.stageInsert(
                                        half, view, i, fluid, components, budgetMb)
                                : owner.staging.stageExtract(
                                        half, view, i, fluid, components, budgetMb);
                moved += step;
                budgetMb -= step;
            }
            return moved;
        }

        @Override
        public long extract(
                int index,
                Fluid fluid,
                DataComponentPatch components,
                long budgetMb,
                TransactionContext transaction) {
            if (index >= view.tankCount()) return 0L;
            FluidHandler provider = view.half(false, fluid);
            if (provider == null) return 0L;
            owner.updateSnapshots(transaction);
            return owner.staging.stageExtract(provider, view, index, fluid, components, budgetMb);
        }

        @Override
        public int tankCount() {
            return view.tankCount();
        }

        @Override
        public FluidVariant resource(int index) {
            if (index >= view.tankCount()) return FluidVariant.blank();
            Fluid fluid = owner.staging.resource(view, index);
            return fluid == Fluids.EMPTY
                    ? FluidVariant.blank()
                    : FluidVariant.of(fluid, owner.staging.components(view, index));
        }

        @Override
        public long amountMb(int index) {
            return index >= view.tankCount() ? 0 : owner.staging.amountMb(view, index);
        }

        @Override
        public long capacityMb(int index) {
            return index >= view.tankCount() ? 0 : owner.staging.capacityMb(view, index);
        }
    }

    private static final class Face implements Storage<FluidVariant> {
        private Backing backing = Severed.BACKING;
        private final List<StorageView<FluidVariant>> views = new ArrayList<>();

        @Override
        public boolean supportsInsertion() {
            return backing.supports(true);
        }

        @Override
        public boolean supportsExtraction() {
            return backing.supports(false);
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
                            resource.getFluid(),
                            resource.getComponentsPatch(),
                            maxAmount / DROPLETS_PER_MB,
                            transaction,
                            in)
                    * DROPLETS_PER_MB;
        }

        @Override
        public Iterator<StorageView<FluidVariant>> iterator() {
            int count = backing.tankCount();
            while (views.size() < count) views.add(new TankView(this, views.size()));
            return views.subList(0, count).iterator();
        }
    }

    private record TankView(Face face, int index) implements StorageView<FluidVariant> {
        @Override
        public long extract(FluidVariant resource, long maxAmount, TransactionContext transaction) {
            if (resource.isBlank() || maxAmount < DROPLETS_PER_MB) return 0L;
            return face.backing.extract(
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
