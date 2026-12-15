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

package com.hbm.blocks.machine.rbmk;

import com.hbm.api.fluidmk2.FluidCaps;
import com.hbm.api.fluidmk2.FluidFace;
import com.hbm.api.fluidmk2.FluidHandler;
import com.hbm.api.fluidmk2.FluidPassthrough;
import com.hbm.api.fluidmk2.FlushIndex;
import com.hbm.blockentity.machine.rbmk.RBMKBaseBlockEntity;
import com.hbm.blockentity.machine.rbmk.RbmkParams;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.capability.CapabilityBlock;
import com.hbm.capability.MachineCaps;
import com.hbm.capability.NtmCapabilities;
import com.hbm.inventory.fluid.NTMFluidProperties;
import com.hbm.inventory.fluid.NTMFluids;
import com.hbm.inventory.fluid.trait.CoolableTrait;
import com.hbm.inventory.fluid.trait.HeatableTrait;
import com.hbm.platform.Caps;
import com.hbm.registration.RegistryHandle;
import com.hbm.uninos.graph.LevelNodeGraph;
import com.hbm.uninos.graph.PhysicalGraph;
import com.hbm.util.ChunkUtil;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.redstone.Orientation;
import org.jspecify.annotations.Nullable;

public class RBMKLoaderBlock extends Block implements CapabilityBlock {
    private static final int OUTPUT_FACES = 0x3F & ~(1 << Direction.UP.ordinal());
    private static final MachineCaps CAPS =
            MachineCaps.blockKeyed().fluidIn().fluidOut().selfProvided();

    public RBMKLoaderBlock(Properties props) {
        super(props);
    }

    @Override
    public boolean hasFluidContact(
            Level level, BlockPos pos, BlockState state, Direction side, Fluid fluid) {
        if (side == Direction.UP) return NTMFluidProperties.hasTrait(fluid, HeatableTrait.class);
        return NTMFluidProperties.hasTrait(fluid, CoolableTrait.class)
                || fluid == NTMFluids.PERFLUOROMETHYL;
    }

    private static @Nullable RBMKBaseBlockEntity column(
            Level level, BlockPos pos, @Nullable RBMKBaseBlockEntity loading) {
        boolean blocked = false;
        for (int up = 1; up <= 2; up++) {
            BlockPos at = pos.above(up);
            BlockState state = ChunkUtil.blockStateIfLoaded(level, at);
            if (state == null) return null;
            if (state.getBlock() instanceof RBMKLoaderBlock) {
                blocked = true;
                continue;
            }
            BlockEntity be =
                    loading != null && loading.getBlockPos().equals(at)
                            ? loading
                            : ChunkUtil.blockEntityIfLoaded(level, at);
            if (be instanceof RBMKBaseBlockEntity rbmk && rbmk instanceof FluidHandler) {
                if (level instanceof ServerLevel server
                        && FluidPassthrough.selected(rbmk.getBlockState())) {
                    if (pos.equals(fluidContact(server, at, true))) return rbmk;
                } else if (!blocked) return rbmk;
            }
        }
        return null;
    }

    private static @Nullable FluidHandler provider(
            Level level, BlockPos pos, @Nullable FluidFace face) {
        RBMKBaseBlockEntity owner = column(level, pos, null);
        if (owner == null
                || face != null
                        && face.side() == Direction.UP
                        && !FluidPassthrough.selected(owner.getBlockState())) return null;
        return (FluidHandler) owner;
    }

    @Override
    public MachineCaps caps() {
        return CAPS;
    }

    @Override
    public void declareExtraCaps(RegistryHandle<? extends Block> self) {
        Caps.pendingBlocks.add(
                new Caps.BlockRegistration<>(
                        FluidCaps.PROVIDER,
                        (Supplier<? extends Block>) self,
                        (level, pos, state, be, face) -> provider(level, pos, face)));
        Caps.pendingBlocks.add(
                new Caps.BlockRegistration<>(
                        FluidCaps.RECEIVER,
                        (Supplier<? extends Block>) self,
                        (level, pos, state, be, face) -> {
                            RBMKBaseBlockEntity owner = column(level, pos, null);
                            return owner != null
                                            && FluidPassthrough.selected(owner.getBlockState())
                                            && (MachineCaps.declaredDomains(owner)
                                                            & MachineCaps.FLUID_IN)
                                                    != 0
                                    ? (FluidHandler) owner
                                    : null;
                        }));
    }

    @Override
    protected void onPlace(
            BlockState state,
            Level level,
            BlockPos pos,
            BlockState oldState,
            boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level instanceof ServerLevel server && !oldState.is(this)) refresh(server, pos, null);
    }

    @Override
    protected void neighborChanged(
            BlockState state,
            Level level,
            BlockPos pos,
            Block block,
            @Nullable Orientation orientation,
            boolean movedByPiston) {
        super.neighborChanged(state, level, pos, block, orientation, movedByPiston);
        if (level instanceof ServerLevel server) refresh(server, pos, null);
    }

    @Override
    protected void affectNeighborsAfterRemoval(
            BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        refresh(level, pos, null);
    }

    public static void refreshBelow(ServerLevel level, RBMKBaseBlockEntity column) {
        if (!FluidPassthrough.selected(column.getBlockState())) {
            for (int down = 1; down <= 2; down++) {
                BlockPos at = column.getBlockPos().below(down);
                BlockState state = ChunkUtil.blockStateIfLoaded(level, at);
                if (state != null && state.getBlock() instanceof RBMKLoaderBlock)
                    refresh(level, at, column);
            }
            return;
        }
        FluidPassthrough.Snapshot previous = FluidPassthrough.beforeChange(column);
        BlockPos core = column.getBlockPos();
        BlockPos contact = fluidContact(level, core, true);
        int domains =
                MachineCaps.declaredDomains(column)
                        & (MachineCaps.FLUID_IN | MachineCaps.FLUID_OUT);
        for (int down = 1; down <= 2; down++) {
            BlockPos at = core.below(down);
            var endpoint =
                    ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                            .hbm$endpoints()
                            .declared(at.asLong());
            if (at.equals(contact))
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                        .hbm$endpoints()
                        .declare(at, core, 0x3F, domains);
            else if (endpoint != null && endpoint.owner() == core.asLong())
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                        .hbm$endpoints()
                        .withdraw(at);
            changed(level, at);
        }
        FluidPassthrough.afterChange(column, previous);
        Caps.invalidateCaps(level, core);
        Caps.invalidateCaps(level, core.above(RbmkParams.heightAboveCore()));
        LevelNodeGraph.invalidateTransportAround(level, core);
        PhysicalGraph.refreshAround(level, core);
    }

    private static void refresh(
            ServerLevel level, BlockPos pos, @Nullable RBMKBaseBlockEntity loading) {
        ReferenceOpenHashSet<RBMKBaseBlockEntity> owners = new ReferenceOpenHashSet<>();
        var previous =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                        .hbm$endpoints()
                        .declared(pos.asLong());
        if (previous != null) {
            BlockEntity be = ChunkUtil.blockEntityIfLoaded(level, BlockPos.of(previous.owner()));
            if (be instanceof RBMKBaseBlockEntity owner) owners.add(owner);
        }
        for (int up = 1; up <= 2; up++) {
            BlockPos at = pos.above(up);
            BlockEntity be =
                    loading != null && loading.getBlockPos().equals(at)
                            ? loading
                            : ChunkUtil.blockEntityIfLoaded(level, at);
            if (be instanceof RBMKBaseBlockEntity owner) owners.add(owner);
        }
        boolean selected = false;
        for (RBMKBaseBlockEntity owner : owners) {
            if (!FluidPassthrough.selected(owner.getBlockState())) continue;
            selected = true;
            refreshBelow(level, owner);
        }
        if (selected) return;
        BlockState state = ChunkUtil.blockStateIfLoaded(level, pos);
        RBMKBaseBlockEntity owner =
                state != null && state.getBlock() instanceof RBMKLoaderBlock
                        ? column(level, pos, loading)
                        : null;
        if (owner == null)
            ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                    .hbm$endpoints()
                    .withdraw(pos);
        else
            ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                    .hbm$endpoints()
                    .declare(pos, owner.getBlockPos(), OUTPUT_FACES, MachineCaps.FLUID_OUT);
        changed(level, pos);
    }

    private static void changed(ServerLevel level, BlockPos pos) {
        MultiblockCoreBlock.notifyCell(level, pos);

        FlushIndex.invalidateAt(level, pos.above().asLong());
        FlushIndex.invalidateAt(level, pos.above(2).asLong());
    }

    public static void visitFluidContacts(
            ServerLevel level,
            BlockPos core,
            boolean current,
            BiConsumer<BlockPos, Direction> visitor) {
        visitor.accept(core.above(RbmkParams.heightAboveCore()), Direction.UP);
        BlockPos contact = fluidContact(level, core, current);
        if (contact == null || contact.equals(core.below(2))) visitor.accept(core, Direction.DOWN);
        if (contact != null) for (Direction side : Direction.VALUES) visitor.accept(contact, side);
    }

    public static void declareColumnEnds(RegistryHandle<? extends Block> column) {
        Caps.pendingBlocks.add(
                new Caps.BlockRegistration<>(
                        FluidCaps.RECEIVER,
                        (Supplier<? extends Block>) column,
                        (level, pos, state, be, face) ->
                                columnEnd(
                                        level,
                                        pos,
                                        state,
                                        face,
                                        NtmCapabilities.CapRole.FLUID_IN)));
        Caps.pendingBlocks.add(
                new Caps.BlockRegistration<>(
                        FluidCaps.PROVIDER,
                        (Supplier<? extends Block>) column,
                        (level, pos, state, be, face) ->
                                columnEnd(
                                        level,
                                        pos,
                                        state,
                                        face,
                                        NtmCapabilities.CapRole.FLUID_OUT)));
    }

    public static @Nullable BlockPos fluidContact(
            ServerLevel level, BlockPos core, boolean current) {
        for (int down = 2; down >= 1; down--) {
            BlockPos at = core.below(down);
            if (current) {
                BlockState state = ChunkUtil.blockStateIfLoaded(level, at);
                if (state != null && state.getBlock() instanceof RBMKLoaderBlock) return at;
            } else {
                var endpoint =
                        ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                                .hbm$endpoints()
                                .declared(at.asLong());
                if (endpoint != null && endpoint.owner() == core.asLong()) return at;
            }
        }
        return null;
    }

    private static @Nullable FluidHandler columnEnd(
            Level level,
            BlockPos pos,
            BlockState state,
            FluidFace face,
            NtmCapabilities.CapRole role) {
        Direction side = face.side();
        if (level instanceof ServerLevel server && side != null) {
            BlockPos core = MultiblockSurface.coreOfAny(level, pos, state);
            if (core == null
                    || (fluidContactMask(server, core, pos, true) & 1 << side.ordinal()) == 0)
                return null;
        }
        return NtmCapabilities.surfaceCap(level, pos, state, face, FluidHandler.class, role);
    }

    public static int fluidContactMask(
            ServerLevel level, BlockPos core, BlockPos cell, boolean current) {
        BlockPos contact = fluidContact(level, core, current);
        if (cell.equals(contact)) return 0x3F;
        if (cell.equals(core) && (contact == null || contact.equals(core.below(2))))
            return 1 << Direction.DOWN.ordinal();
        return cell.equals(core.above(RbmkParams.heightAboveCore()))
                ? 1 << Direction.UP.ordinal()
                : 0;
    }
}
