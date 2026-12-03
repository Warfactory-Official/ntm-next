/*
 * SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
 * SPDX-FileCopyrightText: HbmMods (The Bobcat)
 * SPDX-License-Identifier: LGPL-3.0-only
 *
 * Copyright (C) 2026 movblock. All rights reserved.
 * Copyright (C) HbmMods (The Bobcat). All rights reserved.
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS FILE HEADER.
 *
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License version 3 only,
 * as published by the Free Software Foundation.
 * This code is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public
 * License for more details.
 * 
 * You should have received a copy of the GNU Lesser General Public License
 * along with this code. If not, see <https://www.gnu.org/licenses/>.
 *
 * Under GPLv3 §7(c) and §7(e), these additional terms apply to LGPL-covered
 * material authored by movblock:
 *
 * - the license grants no rights to the name "NTM NEXT";
 * - a modified version must not be named NTM NEXT or presented as the
 *   official release, and must be marked as different from it.
 *
 * Accurately identifying a work as derived from NTM NEXT does not violate
 * these additional terms, provided it is clearly distinguished from the
 * official release and does not imply endorsement. Ports are encouraged to
 * acknowledge NTM NEXT as their upstream project and provide a link to it.
 */

package com.hbm.blockentity.machine;

import com.hbm.api.redstoneoverradio.RadioValueProvider;
import com.hbm.api.tile.MachineReadout;
import com.hbm.blockentity.BlockEntityTicks;
import com.hbm.blocks.ModBlockEntities;
import com.hbm.handler.radiation.RadiationSystemNT;
import com.hbm.sound.ModSounds;
import com.hbm.sound.WorldSounds;
import com.hbm.util.ContaminationUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import static com.hbm.api.redstoneoverradio.RadioCommandParser.VAL;

public class GeigerBlockEntity extends BlockEntity
        implements BlockEntityTicks, RadioValueProvider, MachineReadout {

    public static final String[] ROR =
            new String[] {
                VAL + "rad",
            };

    private int timer;
    public double ticker;

    public GeigerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.GEIGER.get(), pos, state);
    }

    private static int pick(double x, ServerLevel level) {
        List<Integer> list = new ArrayList<>();
        if (x < 1) list.add(0);
        if (x < 5) list.add(0);
        if (x < 10) list.add(1);
        if (x > 5 && x < 15) list.add(2);
        if (x > 10 && x < 20) list.add(3);
        if (x > 15 && x < 25) list.add(4);
        if (x > 20 && x < 30) list.add(5);
        if (x > 25) list.add(6);
        return list.get(level.getRandom().nextInt(list.size()));
    }

    @Override
    public void tickServer() {
        var level = (ServerLevel) this.level;
        timer++;
        if (timer >= 10) {
            timer = 0;
            ticker = check();
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
        if (timer % 5 == 0) {
            if (ticker > 0D) {
                int r = pick(ticker, level);
                if (r > 0) play(level, r);
            } else if (level.getRandom().nextInt(50) == 0) {
                play(level, 1);
            }
        }
    }

    private void play(ServerLevel level, int r) {
        WorldSounds.machine(
                level,
                null,
                worldPosition.getX(),
                worldPosition.getY(),
                worldPosition.getZ(),
                ModSounds.GEIGER[r - 1].get(),
                SoundSource.BLOCKS,
                1.0F,
                1.0F);
    }

    public float check() {
        return level instanceof ServerLevel sl
                ? (float) RadiationSystemNT.getRadForCoord(sl, worldPosition)
                : 0F;
    }

    public int comparatorPower() {
        return Math.clamp((int) Math.ceil(check() / 5F), 0, 15);
    }

    @Override
    public void appendReadout(Consumer<Component> lines) {
        lines.accept(ContaminationUtil.radLine("geiger.chunkRad", ticker));
    }

    @Override
    public String[] getFunctionInfo() {
        return ROR;
    }

    @Override
    public @Nullable String getRadioValue(String name) {
        if ((VAL + "rad").equals(name)) return "" + (int) Math.ceil(ticker);
        return null;
    }
}
