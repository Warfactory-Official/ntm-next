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

import com.hbm.api.fluidmk2.FluidCaps;
import com.hbm.api.fluidmk2.FluidFace;
import com.hbm.api.fluidmk2.FluidHandler;
import com.hbm.capability.NtmCapabilities.CapRole;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

public final class MachineFluidHandler implements ResourceHandler<FluidResource> {
    private static final ResourceHandler<FluidResource> DEAD =
            new ResourceHandler<>() {
                @Override
                public int size() {
                    return 0;
                }

                @Override
                public FluidResource getResource(int index) {
                    return FluidResource.EMPTY;
                }

                @Override
                public long getAmountAsLong(int index) {
                    return 0L;
                }

                @Override
                public long getCapacityAsLong(int index, FluidResource resource) {
                    return 0L;
                }

                @Override
                public boolean isValid(int index, FluidResource resource) {
                    return false;
                }

                @Override
                public int insert(
                        int index,
                        FluidResource resource,
                        int amount,
                        TransactionContext transaction) {
                    return 0;
                }

                @Override
                public int extract(
                        int index,
                        FluidResource resource,
                        int amount,
                        TransactionContext transaction) {
                    return 0;
                }
            };

    private ResourceHandler<FluidResource> view = DEAD;

    private MachineFluidHandler() {}

    public static @Nullable MachineFluidHandler at(
            Level level, BlockPos pos, @Nullable Direction side) {
        if (side == null) return null;
        CapRole role = CapRole.FLUID_IN;
        FluidHandler machine =
                FluidCaps.RECEIVER.getCapability(level, pos, null, null, FluidFace.any(side));
        if (machine == null) {
            role = CapRole.FLUID_OUT;
            machine = FluidCaps.PROVIDER.getCapability(level, pos, null, null, FluidFace.any(side));
        }
        if (machine == null) return null;
        BlockEntity owner = ForeignFluidStaging.ownerOf(level, pos, side, machine, role);
        if (owner == null || !ForeignFluidStaging.hasTanks(machine)) return null;
        return Journal.of(owner).face(pos, side).handler;
    }

    @Override
    public int size() {
        return view.size();
    }

    @Override
    public FluidResource getResource(int index) {
        return view.getResource(index);
    }

    @Override
    public long getAmountAsLong(int index) {
        return view.getAmountAsLong(index);
    }

    @Override
    public long getCapacityAsLong(int index, FluidResource resource) {
        return view.getCapacityAsLong(index, resource);
    }

    @Override
    public boolean isValid(int index, FluidResource resource) {
        return view.isValid(index, resource);
    }

    @Override
    public int insert(
            int index, FluidResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        return view.insert(index, resource, amount, transaction);
    }

    @Override
    public int extract(
            int index, FluidResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        return view.extract(index, resource, amount, transaction);
    }

    private static final class Face implements ResourceHandler<FluidResource> {

        final MachineFluidHandler handler = new MachineFluidHandler();
        private final Journal journal;
        private final ForeignFluidStaging.FaceView view;

        Face(Journal journal, BlockPos pos, Direction side) {
            this.journal = journal;
            view = journal.staging.view(pos, side);
        }

        @Override
        public int size() {
            return view.tankCount();
        }

        @Override
        public FluidResource getResource(int index) {
            return index >= view.tankCount()
                    ? FluidResource.EMPTY
                    : FluidResource.of(
                            journal.staging.resource(view, index),
                            journal.staging.components(view, index));
        }

        @Override
        public long getAmountAsLong(int index) {
            return index >= view.tankCount() ? 0 : journal.staging.amountMb(view, index);
        }

        @Override
        public long getCapacityAsLong(int index, FluidResource resource) {
            if (index >= view.tankCount()) return 0;
            var tank = view.tank(index);
            var components = resource.getComponentsPatch();
            return components.isEmpty()
                            || tank.accepts(resource.getFluid(), components)
                            || tank.provides(resource.getFluid(), components)
                    ? journal.staging.capacityMb(view, index)
                    : 0;
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            if (index >= view.tankCount() || resource.isEmpty()) return false;
            Fluid fluid = resource.getFluid();
            return journal.staging.insertableMb(
                            view.half(true, fluid),
                            view,
                            index,
                            fluid,
                            resource.getComponentsPatch())
                    > 0;
        }

        @Override
        public int insert(
                int index, FluidResource resource, int amount, TransactionContext transaction) {
            if (index >= view.tankCount()) return 0;
            Fluid fluid = resource.getFluid();
            FluidHandler receiver = view.half(true, fluid);
            if (receiver == null) return 0;
            journal.updateSnapshots(transaction);
            return (int)
                    journal.staging.stageInsert(
                            receiver, view, index, fluid, resource.getComponentsPatch(), amount);
        }

        @Override
        public int extract(
                int index, FluidResource resource, int amount, TransactionContext transaction) {
            if (index >= view.tankCount()) return 0;
            Fluid fluid = resource.getFluid();
            FluidHandler provider = view.half(false, fluid);
            if (provider == null) return 0;
            journal.updateSnapshots(transaction);
            return (int)
                    journal.staging.stageExtract(
                            provider, view, index, fluid, resource.getComponentsPatch(), amount);
        }
    }

    private static final class Journal extends SnapshotJournal<ForeignFluidStaging.Saved>
            implements Binding {
        private final ForeignFluidStaging staging;
        private final Long2ObjectOpenHashMap<Face[]> faces = new Long2ObjectOpenHashMap<>();
        private boolean severed;

        private Journal(BlockEntity owner) {
            staging = new ForeignFluidStaging(owner);
        }

        static Journal of(BlockEntity owner) {
            ForeignBridges bridges = ForeignBridges.of(owner);
            if (bridges.fluid(owner) instanceof Journal held) return held;
            Journal journal = new Journal(owner);
            bridges.fluid(owner, journal);
            return journal;
        }

        Face face(BlockPos pos, Direction side) {
            Face[] row =
                    faces.computeIfAbsent(pos.asLong(), _ -> new Face[6]);
            Face face = row[side.ordinal()];
            if (face == null) {
                row[side.ordinal()] = face = new Face(this, pos, side);
                if (!severed) face.handler.view = face;
            }
            return face;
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
            for (Face[] row : faces.values()) {
                for (Face face : row) {
                    if (face != null) face.handler.view = live ? face : DEAD;
                }
            }
        }

        @Override
        protected ForeignFluidStaging.Saved createSnapshot() {
            return staging.save();
        }

        @Override
        protected void revertToSnapshot(ForeignFluidStaging.Saved snapshot) {
            staging.restore(snapshot);
        }

        @Override
        protected void onRootCommit(ForeignFluidStaging.Saved originalState) {
            staging.commit();
        }
    }
}
