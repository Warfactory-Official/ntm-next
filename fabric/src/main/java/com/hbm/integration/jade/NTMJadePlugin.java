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

package com.hbm.integration.jade;

import com.hbm.api.energymk2.EnergyHandler;
import com.hbm.api.tile.MachineReadout;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.integration.ProbeReadouts;
import com.hbm.inventory.fluid.tank.FluidTankAccess;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.util.RegistryUtil;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.StreamServerDataProvider;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.fluid.JadeFluidObject;
import snownee.jade.api.view.ClientViewGroup;
import snownee.jade.api.view.EnergyView;
import snownee.jade.api.view.FluidView;
import snownee.jade.api.view.IClientExtensionProvider;
import snownee.jade.api.view.IServerExtensionProvider;
import snownee.jade.api.view.ViewGroup;

@WailaPlugin
public final class NTMJadePlugin implements IWailaPlugin {

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerEnergyStorage(Energy.INSTANCE, BlockEntity.class);
        registration.registerFluidStorage(Fluids.INSTANCE, BlockEntity.class);
        registration.registerBlockDataProvider(Readout.INSTANCE, BlockEntity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerEnergyStorageClient(Energy.INSTANCE);
        registration.registerFluidStorageClient(Fluids.INSTANCE);
        registration.registerBlockComponent(ReadoutClient.INSTANCE, Block.class);
        registration.addRayTraceCallback(
                (hit, accessor, original) -> toCore(registration, accessor));
    }

    private static Accessor<?> toCore(IWailaClientRegistration registration, Accessor<?> accessor) {
        if (!(accessor instanceof BlockAccessor cell)
                || !MultiblockSurface.isFoldedCell(cell.getBlockState())) {
            return accessor;
        }
        Level level = cell.getLevel();
        BlockPos core = MultiblockSurface.clientCoreOf(level, cell.getPosition());
        if (core == null) return registration.emptyAccessor().hit(cell.getHitResult()).build();
        return registration
                .blockAccessor()
                .from(cell)
                .blockState(level.getBlockState(core))
                .blockEntity(() -> level.getBlockEntity(core))
                .hit(cell.getHitResult().withPosition(core))
                .build();
    }

    private static final class Energy
            implements IServerExtensionProvider<EnergyView.Data>,
                    IClientExtensionProvider<EnergyView.Data, EnergyView> {
        static final Energy INSTANCE = new Energy();

        @Override
        public Identifier getUid() {
            return RegistryUtil.id("energy_storage");
        }

        @Override
        public @Nullable List<ViewGroup<EnergyView.Data>> getGroups(Accessor<?> accessor) {
            if (!(accessor.getTarget() instanceof EnergyHandler machine)
                    || machine.getMaxPower() <= 0) return null;
            return List.of(
                    new ViewGroup<>(
                            List.of(
                                    new EnergyView.Data(
                                            machine.getPower(), machine.getMaxPower()))));
        }

        @Override
        public boolean shouldRequestData(Accessor<?> accessor) {
            return accessor.getTarget() instanceof EnergyHandler;
        }

        @Override
        public List<ClientViewGroup<EnergyView>> getClientGroups(
                Accessor<?> accessor, List<ViewGroup<EnergyView.Data>> groups) {
            return ClientViewGroup.map(groups, data -> EnergyView.read(data, "HE"), null);
        }
    }

    private static final class Readout
            implements StreamServerDataProvider<BlockAccessor, List<Component>> {
        static final Readout INSTANCE = new Readout();

        @Override
        public Identifier getUid() {
            return RegistryUtil.id("readout");
        }

        @Override
        public boolean shouldRequestData(BlockAccessor accessor) {
            return accessor.getBlockEntity() instanceof MachineReadout;
        }

        @Override
        public @Nullable List<Component> streamData(BlockAccessor accessor) {
            List<Component> lines = ProbeReadouts.of(accessor.getBlockEntity());
            return lines.isEmpty() ? null : lines;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, List<Component>> streamCodec() {
            return ProbeReadouts.STREAM_CODEC;
        }
    }

    private static final class ReadoutClient implements IBlockComponentProvider {
        static final ReadoutClient INSTANCE = new ReadoutClient();

        @Override
        public Identifier getUid() {
            return Readout.INSTANCE.getUid();
        }

        @Override
        public int getDefaultPriority() {
            return 1100;
        }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            Readout.INSTANCE.decodeFromData(accessor).ifPresent(tooltip::addAll);
        }
    }

    private static final class Fluids
            implements IServerExtensionProvider<FluidView.Data>,
                    IClientExtensionProvider<FluidView.Data, FluidView> {
        static final Fluids INSTANCE = new Fluids();

        @Override
        public Identifier getUid() {
            return RegistryUtil.id("fluid_storage");
        }

        @Override
        public @Nullable List<ViewGroup<FluidView.Data>> getGroups(Accessor<?> accessor) {
            if (!(accessor.getTarget() instanceof FluidTankAccess tanks)) return null;
            if (tanks.tankCount() == 0) return null;
            List<FluidView.Data> views = new ArrayList<>(tanks.tankCount());
            for (int i = 0; i < tanks.tankCount(); i++) {
                FluidTankNTM tank = tanks.tank(i);
                Fluid fluid = tank.getFluid();
                JadeFluidObject content =
                        fluid == null
                                ? JadeFluidObject.empty()
                                : JadeFluidObject.of(fluid, toPlatform(tank.getFill()));
                views.add(new FluidView.Data(content, toPlatform(tank.getMaxFill())));
            }
            return List.of(new ViewGroup<>(views));
        }

        @Override
        public boolean shouldRequestData(Accessor<?> accessor) {
            return accessor.getTarget() instanceof FluidTankAccess;
        }

        @Override
        public List<ClientViewGroup<FluidView>> getClientGroups(
                Accessor<?> accessor, List<ViewGroup<FluidView.Data>> groups) {
            return ClientViewGroup.map(groups, FluidView::readDefault, null);
        }

        private static long toPlatform(int millibuckets) {
            return millibuckets * JadeFluidObject.bucketVolume() / 1000L;
        }
    }
}
