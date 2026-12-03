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
import com.hbm.inventory.fluid.tank.FluidTankAccess;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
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
        FluidHandler machine = resolve(level, pos, side, null, true);
        if (machine == null) machine = resolve(level, pos, side, null, false);
        if (machine == null || ForeignFluidStaging.tanksOf(machine).tankCount() == 0) return null;
        BlockEntity owner = ForeignFluidStaging.ownerOf(level, pos, side, machine);
        if (owner == null) return null;
        return Journal.of(owner, machine).face(level, pos, side).handler;
    }

    private static @Nullable FluidHandler resolve(
            Level level, BlockPos pos, Direction side, @Nullable Fluid fluid, boolean receiver) {
        return level.getCapability(
                receiver ? FluidCaps.RECEIVER : FluidCaps.PROVIDER, pos, FluidFace.of(side, fluid));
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
        private final Level level;
        private final BlockPos pos;
        private final Direction side;

        Face(Journal journal, Level level, BlockPos pos, Direction side) {
            this.journal = journal;
            this.level = level;
            this.pos = pos;
            this.side = side;
        }

        private FluidTankAccess tanks() {
            FluidTankAccess tanks = FluidTankAccess.of(journal.machine);
            return tanks.tankCount() == journal.staging.tanks() ? tanks : FluidTankAccess.EMPTY;
        }

        @Override
        public int size() {
            return journal.staging.tanks();
        }

        @Override
        public FluidResource getResource(int index) {
            FluidTankAccess tanks = tanks();
            if (index >= tanks.tankCount()) return FluidResource.EMPTY;
            return FluidResource.of(
                    journal.staging.resource(tanks, index),
                    journal.staging.components(tanks, index));
        }

        @Override
        public long getAmountAsLong(int index) {
            FluidTankAccess tanks = tanks();
            return index >= tanks.tankCount() ? 0L : journal.staging.amountMb(tanks, index);
        }

        @Override
        public long getCapacityAsLong(int index, FluidResource resource) {
            FluidTankAccess tanks = tanks();
            if (index >= tanks.tankCount()) return 0L;
            FluidTankNTM tank = tanks.tank(index);
            DataComponentPatch components = resource.getComponentsPatch();
            return components.isEmpty()
                            || tank.accepts(resource.getFluid(), components)
                            || tank.provides(resource.getFluid(), components)
                    ? journal.staging.capacityMb(tanks, index)
                    : 0L;
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            FluidTankAccess tanks = tanks();
            if (index >= tanks.tankCount() || resource.isEmpty()) return false;
            return journal.staging.insertableMb(
                            resolve(level, pos, side, resource.getFluid(), true),
                            tanks,
                            index,
                            resource.getFluid(),
                            resource.getComponentsPatch())
                    > 0L;
        }

        @Override
        public int insert(
                int index, FluidResource resource, int amount, TransactionContext transaction) {
            FluidTankAccess tanks = tanks();
            if (index >= tanks.tankCount()) return 0;
            Fluid fluid = resource.getFluid();
            FluidHandler receiver = resolve(level, pos, side, fluid, true);
            if (receiver == null) return 0;
            journal.updateSnapshots(transaction);
            return (int)
                    journal.staging.stageInsert(
                            receiver, tanks, index, fluid, resource.getComponentsPatch(), amount);
        }

        @Override
        public int extract(
                int index, FluidResource resource, int amount, TransactionContext transaction) {
            FluidTankAccess tanks = tanks();
            if (index >= tanks.tankCount()) return 0;
            Fluid fluid = resource.getFluid();
            FluidHandler provider = resolve(level, pos, side, fluid, false);
            if (provider == null) return 0;
            journal.updateSnapshots(transaction);
            return (int)
                    journal.staging.stageExtract(
                            provider, tanks, index, fluid, resource.getComponentsPatch(), amount);
        }
    }

    private static final class Journal extends SnapshotJournal<ForeignFluidStaging.Saved>
            implements Binding {

        private final FluidHandler machine;
        private final ForeignFluidStaging staging;
        private final Long2ObjectOpenHashMap<Face[]> faces = new Long2ObjectOpenHashMap<>();
        private boolean severed;

        Journal(FluidHandler machine, BlockEntity owner, int tanks) {
            this.machine = machine;
            this.staging = new ForeignFluidStaging(machine, owner, tanks);
        }

        static Journal of(BlockEntity owner, FluidHandler machine) {
            ForeignBridges bridges = ForeignBridges.of(owner);
            int tanks = FluidTankAccess.of(machine).tankCount();
            Object held = bridges.fluid(machine);
            if (held instanceof Journal journal && journal.staging.tanks() == tanks) return journal;
            if (held instanceof Journal stale) stale.sever();
            Journal fresh = new Journal(machine, owner, tanks);
            bridges.fluid(machine, fresh);
            return fresh;
        }

        Face face(Level level, BlockPos pos, Direction side) {
            Face[] row =
                    faces.computeIfAbsent(pos.asLong(), _ -> new Face[6]);
            Face face = row[side.ordinal()];
            if (face == null) {
                row[side.ordinal()] = face = new Face(this, level, pos.immutable(), side);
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
