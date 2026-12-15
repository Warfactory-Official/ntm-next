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
import com.hbm.api.fluidmk2.FluidFlushSender;
import com.hbm.api.fluidmk2.FluidHandler;
import com.hbm.api.fluidmk2.FluidTankHandler;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.capability.NtmCapabilities.CapRole;
import com.hbm.capability.port.FluidPort;
import com.hbm.inventory.fluid.tank.FluidTankAccess;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.util.ChunkUtil;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.BlockCapability;
import org.jspecify.annotations.Nullable;

public final class ForeignFluidStaging {
    public static final int PRESSURE = 0;
    private final BlockEntity be;
    private final IdentityHashMap<FluidTankNTM, Delta> deltas = new IdentityHashMap<>();
    private final List<Move> moves = new ArrayList<>();

    public ForeignFluidStaging(BlockEntity be) {
        this.be = be;
    }

    public static @Nullable BlockEntity ownerOf(
            Level level, BlockPos pos, Direction side, FluidHandler half, CapRole role) {
        if (half instanceof BlockEntity owner) return owner;
        BlockState state = ChunkUtil.blockStateIfLoaded(level, pos);
        if (state == null) return null;
        BlockEntity owner =
                MultiblockSurface.resolveOwner(level, pos, state, side, role.passivePlane, role);
        if (owner == null && level instanceof ServerLevel server) {
            owner =
                    ((com.hbm.interfaces.injected.ServerLevelExtension) (server))
                            .hbm$endpoints()
                            .resolve(server, pos.asLong(), side, role.bit);
        }
        return owner;
    }

    public static boolean hasTanks(FluidHandler machine) {
        return FluidTankAccess.of(machine).tankCount() != 0;
    }

    private static void visitTanks(
            @Nullable FluidHandler receiver,
            @Nullable FluidHandler provider,
            Consumer<FluidTankNTM> visitor) {
        if (receiver != null && receiver == provider) {
            FluidTankAccess storage = FluidTankAccess.of(receiver);
            for (int i = 0; i < storage.tankCount(); i++) visitor.accept(storage.tank(i));
        } else {
            visitHalf(receiver, true, visitor);
            visitHalf(provider, false, visitor);
        }
    }

    private static void visitHalf(
            @Nullable FluidHandler half, boolean receiving, Consumer<FluidTankNTM> visitor) {
        if (half instanceof FluidPort port) {
            port.visitTanks(receiving ? CapRole.FLUID_IN : CapRole.FLUID_OUT, visitor);
        } else if (half instanceof FluidTankHandler endpoint) {
            for (FluidTankNTM tank :
                    receiving ? endpoint.getReceivingTanks() : endpoint.getSendingTanks())
                visitor.accept(tank);
        } else if (!receiving && half instanceof FluidFlushSender sender) {
            for (FluidTankNTM tank : sender.getSendingTanks()) visitor.accept(tank);
        } else {
            FluidTankAccess storage = FluidTankAccess.of(half);
            for (int i = 0; i < storage.tankCount(); i++) visitor.accept(storage.tank(i));
        }
    }

    public FaceView view(BlockPos pos, Direction side) {
        return new FaceView(this, pos.immutable(), side);
    }

    public Fluid resource(FluidTankAccess tanks, int index) {
        FluidTankNTM tank = tanks.tank(index);
        Delta delta = deltas.get(tank);
        if (delta != null && delta.amount > 0) return delta.fluid;
        Fluid content = tank.getFluid();
        return content == null ? Fluids.EMPTY : content;
    }

    public DataComponentPatch components(FluidTankAccess tanks, int index) {
        FluidTankNTM tank = tanks.tank(index);
        Delta pending = deltas.get(tank);
        return pending != null && pending.amount > 0 ? pending.components : tank.getComponents();
    }

    public long amountMb(FluidTankAccess tanks, int index) {
        FluidTankNTM tank = tanks.tank(index);
        return Math.max(0L, tank.getFill() + delta(tank));
    }

    public long capacityMb(FluidTankAccess tanks, int index) {
        return tanks.tank(index).getMaxFill();
    }

    private long delta(FluidTankNTM tank) {
        Delta pending = deltas.get(tank);
        return pending == null ? 0 : pending.amount;
    }

    private boolean addressable(
            FluidHandler half,
            FluidTankNTM tank,
            Fluid fluid,
            DataComponentPatch components,
            boolean inserts) {
        if (!half.canAccessTank(tank, fluid, components, PRESSURE, inserts)) return false;
        Delta pending = deltas.get(tank);
        return pending == null || pending.fluid == fluid && pending.components.equals(components);
    }

    public long insertableMb(
            @Nullable FluidHandler receiver,
            FluidTankAccess tanks,
            int index,
            Fluid fluid,
            DataComponentPatch components) {
        FluidTankNTM tank = tanks.tank(index);
        if (receiver == null || !addressable(receiver, tank, fluid, components, true)) return 0L;
        long room = (long) tank.getMaxFill() - tank.getFill() - delta(tank);
        long demand =
                Math.min(
                        receiver.getDemand(fluid, components, PRESSURE),
                        receiver.getReceiverSpeed(fluid, PRESSURE));
        return Math.max(0L, Math.min(room, demand - stagedFor(receiver, fluid, components, true)));
    }

    public long extractableMb(
            @Nullable FluidHandler provider,
            FluidTankAccess tanks,
            int index,
            Fluid fluid,
            DataComponentPatch components) {
        FluidTankNTM tank = tanks.tank(index);
        if (provider == null || !addressable(provider, tank, fluid, components, false)) return 0L;
        long held = tank.getFill() + delta(tank);
        long offered =
                Math.min(
                        provider.getFluidAvailable(fluid, components, PRESSURE),
                        provider.getProviderSpeed(fluid, PRESSURE));
        return Math.max(
                0L, Math.min(held, offered - stagedFor(provider, fluid, components, false)));
    }

    private long stagedFor(
            FluidHandler half, Fluid fluid, DataComponentPatch components, boolean inserts) {
        long total = 0;
        for (Move move : moves) {
            if (move.fluid == fluid
                    && move.components.equals(components)
                    && move.inserts == inserts
                    && half.canAccessTank(move.tank, fluid, components, PRESSURE, inserts))
                total += move.amount;
        }
        return total;
    }

    public long stageInsert(
            @Nullable FluidHandler receiver,
            FluidTankAccess tanks,
            int index,
            Fluid fluid,
            DataComponentPatch components,
            long maxMb) {
        if (maxMb <= 0) return 0;
        long accepted = Math.min(maxMb, insertableMb(receiver, tanks, index, fluid, components));
        if (accepted <= 0) return 0;
        assert receiver != null;
        FluidTankNTM tank = tanks.tank(index);
        deltas.put(tank, new Delta(delta(tank) + accepted, fluid, components));
        moves.add(new Move(receiver, tank, fluid, components, accepted, true));
        return accepted;
    }

    public long stageExtract(
            @Nullable FluidHandler provider,
            FluidTankAccess tanks,
            int index,
            Fluid fluid,
            DataComponentPatch components,
            long maxMb) {
        if (maxMb <= 0) return 0;
        long given = Math.min(maxMb, extractableMb(provider, tanks, index, fluid, components));
        if (given <= 0) return 0;
        assert provider != null;
        FluidTankNTM tank = tanks.tank(index);
        deltas.put(tank, new Delta(delta(tank) - given, fluid, components));
        moves.add(new Move(provider, tank, fluid, components, given, false));
        return given;
    }

    public Saved save() {
        return new Saved(new IdentityHashMap<>(deltas), List.copyOf(moves));
    }

    public void restore(Saved saved) {
        deltas.clear();
        deltas.putAll(saved.deltas);
        moves.clear();
        moves.addAll(saved.moves);
    }

    public void commit() {
        if (moves.isEmpty()) return;
        for (Move move : moves) {
            if (move.inserts) {
                long refused =
                        move.half.transferFluid(
                                move.tank, move.fluid, move.components, PRESSURE, move.amount);
                assert refused == 0 : "staged insert refused at commit: " + refused;
            } else {
                long extracted =
                        move.half.extractFluid(
                                move.tank, move.fluid, move.components, PRESSURE, move.amount);
                assert extracted == move.amount : "staged extraction refused at commit";
            }
        }
        deltas.clear();
        moves.clear();
        be.setChanged();
    }

    public record Delta(long amount, Fluid fluid, DataComponentPatch components) {}

    public record Move(
            FluidHandler half,
            FluidTankNTM tank,
            Fluid fluid,
            DataComponentPatch components,
            long amount,
            boolean inserts) {}

    public record Saved(Map<FluidTankNTM, Delta> deltas, List<Move> moves) {}

    public static final class FaceView implements FluidTankAccess {
        private final ForeignFluidStaging staging;
        private final BlockPos pos;
        private final Direction side;
        private final Consumer<FluidTankNTM> collector = this::collect;
        private @Nullable FluidHandler receiver;
        private @Nullable FluidHandler provider;
        private FluidTankNTM[] visible = FluidTankAccess.EMPTY_SNAPSHOT;
        private int count;
        private long epoch = Long.MIN_VALUE;
        private boolean gateOpen;

        private FaceView(ForeignFluidStaging staging, BlockPos pos, Direction side) {
            this.staging = staging;
            this.pos = pos;
            this.side = side;
        }

        public @Nullable FluidHandler receiver() {
            refresh();
            return receiver;
        }

        public @Nullable FluidHandler provider() {
            refresh();
            return provider;
        }

        public @Nullable FluidHandler half(boolean receiving, Fluid fluid) {
            return resolve(staging.be.getLevel(), receiving, fluid);
        }

        @Override
        public int tankCount() {
            refresh();
            return count;
        }

        @Override
        public FluidTankNTM tank(int index) {
            refresh();
            return visible[Objects.checkIndex(index, count)];
        }

        private void refresh() {
            Level level = staging.be.getLevel();
            long now =
                    level instanceof ServerLevel server
                            ? ((com.hbm.interfaces.injected.ServerLevelExtension) (server))
                                    .hbm$exposureEpoch()
                            : Long.MIN_VALUE;
            boolean open =
                    MachineCaps.accepts(staging.be, FluidFace.of(side, null), CapRole.FLUID_IN);
            if (now == Long.MIN_VALUE || now != epoch || open != gateOpen) {
                epoch = now;
                gateOpen = open;
                receiver = resolve(level, true, null);
                provider = resolve(level, false, null);
            }
            int previous = count;
            count = 0;
            visitTanks(receiver, provider, collector);
            if (count < previous) Arrays.fill(visible, count, previous, null);
        }

        private void collect(FluidTankNTM tank) {
            for (int i = 0; i < count; i++) if (visible[i] == tank) return;
            if (count == visible.length) visible = Arrays.copyOf(visible, Math.max(4, count * 2));
            visible[count++] = tank;
        }

        private @Nullable FluidHandler resolve(
                Level level, boolean receiving, @Nullable Fluid fluid) {
            FluidHandler half =
                    ((BlockCapability<FluidHandler, FluidFace>)
                                    (receiving ? FluidCaps.RECEIVER : FluidCaps.PROVIDER))
                            .getCapability(level, pos, null, null, FluidFace.of(side, fluid));
            return half != null
                            && ownerOf(
                                            level,
                                            pos,
                                            side,
                                            half,
                                            receiving ? CapRole.FLUID_IN : CapRole.FLUID_OUT)
                                    == staging.be
                    ? half
                    : null;
        }
    }
}
