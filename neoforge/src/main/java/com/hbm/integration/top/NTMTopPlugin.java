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

package com.hbm.integration.top;

import com.hbm.api.energymk2.EnergyHandler;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.integration.ProbeReadouts;
import com.hbm.inventory.fluid.tank.FluidTankAccess;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.uninos.graph.Distribution;
import com.hbm.util.RegistryUtil;
import java.util.function.Function;
import mcjty.theoneprobe.Tools;
import mcjty.theoneprobe.api.Color;
import mcjty.theoneprobe.api.CompoundText;
import mcjty.theoneprobe.api.ElementAlignment;
import mcjty.theoneprobe.api.IProbeConfig;
import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;
import mcjty.theoneprobe.api.IProbeInfoProvider;
import mcjty.theoneprobe.api.IProgressStyle;
import mcjty.theoneprobe.api.ITheOneProbe;
import mcjty.theoneprobe.api.NumberFormat;
import mcjty.theoneprobe.api.ProbeMode;
import mcjty.theoneprobe.api.TextStyleClass;
import mcjty.theoneprobe.apiimpl.elements.ElementProgress;
import mcjty.theoneprobe.config.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

public final class NTMTopPlugin
        implements IProbeInfoProvider, Function<ITheOneProbe, @Nullable Void> {

    private static final Component HE = Component.literal("HE");
    private static final Component MB = Component.literal("mB");

    @Override
    public @Nullable Void apply(ITheOneProbe probe) {
        probe.registerProvider(this);
        probe.registerBlockDisplayOverride(
                (mode, info, player, level, state, data) ->
                        MultiblockSurface.isFoldedCell(state)
                                && MultiblockSurface.coreOfFoldedCell(level, data.getPos(), state)
                                        == null);
        return null;
    }

    @Override
    public Identifier getID() {
        return RegistryUtil.id("storage");
    }

    @Override
    public void addProbeInfo(
            ProbeMode mode,
            IProbeInfo info,
            Player player,
            Level level,
            BlockState state,
            IProbeHitData data) {
        BlockPos pos =
                MultiblockSurface.isFoldedCell(state)
                        ? MultiblockSurface.coreOfFoldedCell(level, data.getPos(), state)
                        : data.getPos();
        if (pos == null) return;
        BlockEntity owner = level.getBlockEntity(pos);
        IProbeConfig config = Config.getRealConfig();
        if (config.getRFMode() > 0
                && owner instanceof EnergyHandler machine
                && machine.getMaxPower() > 0) {
            energy(info, config.getRFMode(), machine.getPower(), machine.getMaxPower());
        }
        if (Tools.show(mode, config.getShowTankSetting())
                && config.getTankMode() > 0
                && owner instanceof FluidTankAccess tanks) {
            for (int i = 0; i < tanks.tankCount(); i++) {
                FluidTankNTM tank = tanks.tank(i);
                Fluid fluid = tank.getFluid();
                if (fluid == null || tank.getFill() <= 0) continue;
                tank(
                        info,
                        config.getTankMode(),
                        new FluidStack(fluid, tank.getFill()),
                        tank.getMaxFill());
            }
        }
        for (Component line : ProbeReadouts.of(owner)) info.mcText(line);
    }

    private static void energy(IProbeInfo info, int rfMode, long power, long maxPower) {
        Component label = ElementProgress.format(power, Config.rfFormat.get(), HE);
        if (rfMode == 1) {
            IProgressStyle style =
                    info.defaultProgressStyle()
                            .suffix(label)
                            .filledColor(Config.rfbarFilledColor)
                            .alternateFilledColor(Config.rfbarAlternateFilledColor)
                            .borderColor(Config.rfbarBorderColor)
                            .numberFormat(NumberFormat.NONE);
            int inner = style.getWidth() - 2;
            info.progress(Distribution.weightedShare(inner, power, maxPower, inner), inner, style);
        } else {
            info.text(CompoundText.create().style(TextStyleClass.PROGRESS).text(label));
        }
    }

    private static void tank(IProbeInfo info, int tankMode, FluidStack stack, int capacity) {
        int contents = stack.getAmount();
        if (tankMode == 1) {
            Color color =
                    stack.getFluid() == Fluids.LAVA
                            ? new Color(255, 139, 27)
                            : new Color(0xffffffff);
            MutableComponent text =
                    Component.empty()
                            .append(ElementProgress.format(contents, Config.tankFormat.get(), MB))
                            .append("/")
                            .append(ElementProgress.format(capacity, Config.tankFormat.get(), MB));
            info.horizontal(
                            info.defaultLayoutStyle()
                                    .alignment(ElementAlignment.ALIGN_CENTER)
                                    .spacing(4))
                    .mcText(stack.getHoverName().copy().append(":"))
                    .tankSimple(
                            capacity,
                            stack,
                            info.defaultProgressStyle()
                                    .numberFormat(NumberFormat.NONE)
                                    .borderlessColor(color, color.darker().darker())
                                    .suffix(text));
        } else {
            info.text(
                    CompoundText.create()
                            .style(TextStyleClass.NAME)
                            .text("Liquid:")
                            .info(stack.getFluidType().getDescriptionId(stack)));
            if (tankMode == 2) {
                info.progress(
                        contents,
                        capacity,
                        info.defaultProgressStyle()
                                .suffix(MB)
                                .filledColor(Config.tankbarFilledColor)
                                .alternateFilledColor(Config.tankbarAlternateFilledColor)
                                .borderColor(Config.tankbarBorderColor)
                                .numberFormat(Config.tankFormat.get()));
            } else {
                info.text(
                        CompoundText.create()
                                .style(TextStyleClass.PROGRESS)
                                .text(
                                        ElementProgress.format(
                                                contents, Config.tankFormat.get(), MB)));
            }
        }
    }
}
