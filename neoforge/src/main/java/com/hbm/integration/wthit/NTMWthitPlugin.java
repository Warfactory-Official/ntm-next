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

package com.hbm.integration.wthit;

import com.hbm.NuclearTech;
import com.hbm.api.energymk2.EnergyHandler;
import com.hbm.blocks.multiblock.MultiblockCellBlock;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.integration.ProbeReadouts;
import com.hbm.inventory.fluid.tank.FluidTankAccess;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.util.RegistryUtil;
import java.util.List;
import mcp.mobius.waila.api.IBlockAccessor;
import mcp.mobius.waila.api.IBlockComponentProvider;
import mcp.mobius.waila.api.IClientRegistrar;
import mcp.mobius.waila.api.ICommonRegistrar;
import mcp.mobius.waila.api.IData;
import mcp.mobius.waila.api.IDataProvider;
import mcp.mobius.waila.api.IDataWriter;
import mcp.mobius.waila.api.IPluginConfig;
import mcp.mobius.waila.api.IServerAccessor;
import mcp.mobius.waila.api.ITargetRedirector;
import mcp.mobius.waila.api.ITooltip;
import mcp.mobius.waila.api.IWailaClientPlugin;
import mcp.mobius.waila.api.IWailaCommonPlugin;
import mcp.mobius.waila.api.data.EnergyData;
import mcp.mobius.waila.api.data.FluidData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

public final class NTMWthitPlugin implements IWailaCommonPlugin, IWailaClientPlugin {

    @Override
    public void register(ICommonRegistrar registrar) {
        registrar.dataType(
                ReadoutData.TYPE,
                ProbeReadouts.STREAM_CODEC.map(ReadoutData::new, ReadoutData::lines));
        registrar.blockData(Storage.INSTANCE, BlockEntity.class);
    }

    @Override
    public void register(IClientRegistrar registrar) {
        registrar.redirect(ToCore.INSTANCE, MultiblockCellBlock.class);
        registrar.redirect(ToCore.INSTANCE, MultiblockCoreBlock.class);
        registrar.body(ReadoutBody.INSTANCE, BlockEntity.class);
        EnergyData.describe(NuclearTech.MOD_ID).unit("HE");
    }

    private record ReadoutData(List<Component> lines) implements IData {
        static final IData.Type<ReadoutData> TYPE = IData.createType(RegistryUtil.id("readout"));

        @Override
        public IData.Type<ReadoutData> type() {
            return TYPE;
        }
    }

    private enum ReadoutBody implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public void appendBody(ITooltip tooltip, IBlockAccessor accessor, IPluginConfig config) {
            ReadoutData data = accessor.getData().get(ReadoutData.TYPE);
            if (data != null) data.lines().forEach(tooltip::addLine);
        }
    }

    private enum ToCore implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public ITargetRedirector.@Nullable Result redirect(
                ITargetRedirector redirect, IBlockAccessor accessor, IPluginConfig config) {
            if (!MultiblockSurface.isFoldedCell(accessor.getBlockState())) return null;
            BlockPos core =
                    MultiblockSurface.clientCoreOf(accessor.getLevel(), accessor.getPosition());
            return core == null
                    ? redirect.toNowhere()
                    : redirect.to(accessor.getBlockHitResult().withPosition(core));
        }
    }

    private enum Storage implements IDataProvider<BlockEntity> {
        INSTANCE;

        @Override
        public void appendData(
                IDataWriter data, IServerAccessor<BlockEntity> accessor, IPluginConfig config) {
            BlockEntity target = accessor.getTarget();
            if (target instanceof EnergyHandler machine && machine.getMaxPower() > 0) {
                data.add(
                        EnergyData.TYPE,
                        result ->
                                result.add(
                                        EnergyData.of(machine.getPower(), machine.getMaxPower())));
            }
            if (target instanceof FluidTankAccess tanks && tanks.tankCount() > 0) {
                data.add(
                        FluidData.TYPE,
                        result -> {
                            FluidData fluids =
                                    FluidData.of(FluidData.Unit.MILLIBUCKETS, tanks.tankCount());
                            for (int i = 0; i < tanks.tankCount(); i++) {
                                FluidTankNTM tank = tanks.tank(i);
                                Fluid fluid = tank.getFluid();
                                if (fluid != null)
                                    fluids.add(
                                            fluid,
                                            DataComponentPatch.EMPTY,
                                            tank.getFill(),
                                            tank.getMaxFill());
                            }
                            result.add(fluids);
                        });
            }
            List<Component> lines = ProbeReadouts.of(target);
            if (!lines.isEmpty()) data.addImmediate(new ReadoutData(lines));
        }
    }
}
