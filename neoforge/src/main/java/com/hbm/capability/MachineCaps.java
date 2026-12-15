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

import com.hbm.api.fluidmk2.FluidFace;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.capability.NtmCapabilities.CapRole;
import com.hbm.platform.FacedContext;
import com.hbm.registration.RegistryHandle;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jspecify.annotations.Nullable;

public final class MachineCaps {

    private static final FaceGate ALL = (be, side, role) -> true;
    private static final BiPredicate<BlockEntity, FluidFace> ALL_FLUID = (be, face) -> true;
    public static final MachineCaps NONE = new MachineCaps(null);
    public static final int POWER_IN = 1;
    public static final int POWER_OUT = 1 << 1;
    public static final int FLUID_IN = 1 << 2;
    public static final int FLUID_OUT = 1 << 3;
    public static final int ITEMS = 1 << 4;
    public static final int ITEMS_AT_CELLS = 1 << 5;
    public static final int FE = 1 << 6;
    final boolean powerIn, powerOut, fluidIn, fluidOut, items, itemsAtCells, fe;
    final boolean selfProvided;
    private final boolean fluidPassthrough;
    private final int declaredBits;
    private final FaceGate faces;
    private final BiPredicate<BlockEntity, FluidFace> fluidFaces;
    private final @Nullable RegistryHandle<? extends BlockEntityType<?>> beType;

    private MachineCaps(@Nullable RegistryHandle<? extends BlockEntityType<?>> beType) {
        this(beType, false, false, false, false, false, false, false, false, false, ALL, ALL_FLUID);
    }

    private MachineCaps(
            @Nullable RegistryHandle<? extends BlockEntityType<?>> beType,
            boolean powerIn,
            boolean powerOut,
            boolean fluidIn,
            boolean fluidOut,
            boolean items,
            boolean itemsAtCells,
            boolean fe,
            boolean selfProvided,
            boolean fluidPassthrough,
            FaceGate faces,
            BiPredicate<BlockEntity, FluidFace> fluidFaces) {
        this.beType = beType;
        this.powerIn = powerIn;
        this.powerOut = powerOut;
        this.fluidIn = fluidIn;
        this.fluidOut = fluidOut;
        this.items = items;
        this.itemsAtCells = itemsAtCells;
        this.fe = fe;
        this.selfProvided = selfProvided;
        this.fluidPassthrough = fluidPassthrough;
        this.faces = faces;
        this.fluidFaces = fluidFaces;
        this.declaredBits =
                (powerIn ? POWER_IN : 0)
                        | (powerOut ? POWER_OUT : 0)
                        | (fluidIn ? FLUID_IN : 0)
                        | (fluidOut ? FLUID_OUT : 0)
                        | (items ? ITEMS : 0)
                        | (itemsAtCells ? ITEMS_AT_CELLS : 0)
                        | (fe ? FE : 0);
    }

    public static MachineCaps of(RegistryHandle<? extends BlockEntityType<?>> beType) {
        return new MachineCaps(beType);
    }

    public static MachineCaps blockKeyed() {
        return new MachineCaps(null);
    }

    public static @Nullable MachineCaps declared(Block block) {
        if (!(block instanceof CapabilityBlock declaring)) return null;
        var caps = ((com.hbm.interfaces.injected.MachineCapsHolder) (block)).hbm$machineCaps();
        if (caps == null)
            ((com.hbm.interfaces.injected.MachineCapsHolder) (block))
                    .hbm$machineCaps(caps = declaring.caps());
        return caps;
    }

    public MachineCaps powerIn() {
        return new MachineCaps(
                beType,
                true,
                powerOut,
                fluidIn,
                fluidOut,
                items,
                itemsAtCells,
                fe,
                selfProvided,
                fluidPassthrough,
                faces,
                fluidFaces);
    }

    public MachineCaps powerOut() {
        return new MachineCaps(
                beType,
                powerIn,
                true,
                fluidIn,
                fluidOut,
                items,
                itemsAtCells,
                fe,
                selfProvided,
                fluidPassthrough,
                faces,
                fluidFaces);
    }

    public MachineCaps fluidIn() {
        return new MachineCaps(
                beType,
                powerIn,
                powerOut,
                true,
                fluidOut,
                items,
                itemsAtCells,
                fe,
                selfProvided,
                fluidPassthrough,
                faces,
                fluidFaces);
    }

    public MachineCaps fluidOut() {
        return new MachineCaps(
                beType,
                powerIn,
                powerOut,
                fluidIn,
                true,
                items,
                itemsAtCells,
                fe,
                selfProvided,
                fluidPassthrough,
                faces,
                fluidFaces);
    }

    public MachineCaps items() {
        return new MachineCaps(
                beType,
                powerIn,
                powerOut,
                fluidIn,
                fluidOut,
                true,
                itemsAtCells,
                fe,
                selfProvided,
                fluidPassthrough,
                faces,
                fluidFaces);
    }

    public MachineCaps itemsAtCells() {
        return new MachineCaps(
                beType,
                powerIn,
                powerOut,
                fluidIn,
                fluidOut,
                items,
                true,
                fe,
                selfProvided,
                fluidPassthrough,
                faces,
                fluidFaces);
    }

    public MachineCaps fe() {
        return new MachineCaps(
                beType,
                powerIn,
                powerOut,
                fluidIn,
                fluidOut,
                items,
                itemsAtCells,
                true,
                selfProvided,
                fluidPassthrough,
                faces,
                fluidFaces);
    }

    public MachineCaps selfProvided() {
        return new MachineCaps(
                beType,
                powerIn,
                powerOut,
                fluidIn,
                fluidOut,
                items,
                itemsAtCells,
                fe,
                true,
                fluidPassthrough,
                faces,
                fluidFaces);
    }

    public MachineCaps fluidPassthrough() {
        return new MachineCaps(
                beType,
                powerIn,
                powerOut,
                fluidIn,
                fluidOut,
                items,
                itemsAtCells,
                fe,
                selfProvided,
                true,
                faces,
                fluidFaces);
    }

    public <BE extends BlockEntity> MachineCaps faces(
            Class<BE> type, BiPredicate<BE, Direction> gate) {
        return new MachineCaps(
                beType,
                powerIn,
                powerOut,
                fluidIn,
                fluidOut,
                items,
                itemsAtCells,
                fe,
                selfProvided,
                fluidPassthrough,
                (be, side, role) -> gate.test(type.cast(be), side),
                fluidFaces);
    }

    public <BE extends BlockEntity> MachineCaps roleFaces(Class<BE> type, RoleGate<BE> gate) {
        return new MachineCaps(
                beType,
                powerIn,
                powerOut,
                fluidIn,
                fluidOut,
                items,
                itemsAtCells,
                fe,
                selfProvided,
                fluidPassthrough,
                (be, side, role) -> gate.test(type.cast(be), side, role),
                fluidFaces);
    }

    public <BE extends BlockEntity> MachineCaps fluidFaces(
            Class<BE> type, BiPredicate<BE, FluidFace> gate) {
        return new MachineCaps(
                beType,
                powerIn,
                powerOut,
                fluidIn,
                fluidOut,
                items,
                itemsAtCells,
                fe,
                selfProvided,
                fluidPassthrough,
                faces,
                (be, face) -> gate.test(type.cast(be), face));
    }

    public boolean hasFluidPassthrough() {
        return fluidPassthrough;
    }

    public int fluidPortGroup(BlockEntity owner, BlockPos cell) {
        return MultiblockSurface.fluidPortGroup(owner, cell);
    }

    public static boolean accepts(BlockEntity owner, @Nullable Object context, CapRole role) {
        if (context == null) return true;
        MachineCaps caps = declared(owner.getBlockState().getBlock());
        if (caps == null) return true;
        if (role.fluid) {
            return caps.fluidFaces.test(
                    owner,
                    context instanceof FluidFace face ? face : FluidFace.any((Direction) context));
        }
        Direction side = FacedContext.sideOf(context);
        return side == null || caps.faces.test(owner, side, role);
    }

    public static int declaredDomains(@Nullable BlockEntity owner) {
        if (owner == null) return 0;
        MachineCaps caps = declared(owner.getBlockState().getBlock());
        int registered = caps == null ? 0 : caps.declaredBits;
        if (!(owner instanceof CapabilityDomains runtime)) return registered;
        int active = runtime.capabilityDomains();
        assert (active & ~registered) == 0 : owner.getType();
        return active;
    }

    public int declaredBits() {
        return declaredBits;
    }

    FaceGate faceGate() {
        return faces;
    }

    BiPredicate<BlockEntity, FluidFace> fluidGate() {
        return fluidFaces;
    }

    RegistryHandle<? extends BlockEntityType<?>> beType() {
        if (beType == null) {
            throw new IllegalStateException(
                    "a cap keyed on the block entity type was declared without one");
        }
        return beType;
    }

    @Nullable RegistryHandle<? extends BlockEntityType<?>> beTypeOrNull() {
        return beType;
    }

    @FunctionalInterface
    interface FaceGate {
        boolean test(BlockEntity be, Direction side, CapRole role);
    }

    @FunctionalInterface
    public interface RoleGate<BE extends BlockEntity> {
        boolean test(BE be, Direction side, CapRole role);
    }
}
