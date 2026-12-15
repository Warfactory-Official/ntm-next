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

package com.hbm.client;

import com.hbm.blockentity.machine.LaunchpadSoyuzBlockEntity;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.entity.missile.SoyuzEntity;
import com.hbm.particle.CoolingTowerParticleOptions;
import com.hbm.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.AABB;

public final class LaunchpadSoyuzEffects {

    private LaunchpadSoyuzEffects() {}

    public static void tick(LaunchpadSoyuzBlockEntity pad) {
        var level = pad.getLevel();
        var pos = pad.getBlockPos();
        var dir = pad.getBlockState().getValue(MultiblockCoreBlock.FACING);
        var rot = dir.getClockWise();
        double x = pos.getX() + 0.5D - dir.getStepX() * 4D - rot.getStepX() * 4D;
        double y = pos.getY() + 4D;
        double z = pos.getZ() + 0.5D - dir.getStepZ() * 4D - rot.getStepZ() * 4D;
        if ((pad.soyuzStatus == LaunchpadSoyuzBlockEntity.SoyuzStatus.FUELING
                        || pad.soyuzStatus == LaunchpadSoyuzBlockEntity.SoyuzStatus.READY
                        || pad.soyuzStatus == LaunchpadSoyuzBlockEntity.SoyuzStatus.LAUNCHING)
                && pad.hasOxidizer()
                && Minecraft.getInstance()
                                .player
                                .distanceToSqr(
                                        pos.getX() + 0.5D, pos.getY() + 2D, pos.getZ() + 0.5D)
                        <= 100D * 100D) {
            var steam =
                    new CoolingTowerParticleOptions.Builder()
                            .setLift(0F)
                            .setBaseScale(0.5F)
                            .setMaxScale(2F)
                            .setLife(70 + level.getRandom().nextInt(30))
                            .noWind()
                            .setStrafe(0.075F)
                            .alphaMod(2F)
                            .build();
            double steamX = x + level.getRandom().nextGaussian() * 0.75D;
            double steamZ = z + level.getRandom().nextGaussian() * 0.75D;
            for (int i = 0; i < 3; i++) {
                level.addParticle(steam, true, false, steamX, y, steamZ, 0D, 0D, 0D);
            }
        }
        AABB plume = new AABB(x - 1D, y, z - 1D, x + 1D, pos.getY() + 14D, z + 1D);
        if (!level.getEntitiesOfClass(SoyuzEntity.class, plume).isEmpty()
                || pad.soyuzStatus == LaunchpadSoyuzBlockEntity.SoyuzStatus.LAUNCHING
                        && pad.countdown <= 20) {
            ClientEffects.spawnSmokeShockRand(
                    level, x, pos.getY() + 1D, z, 50, level.getRandom().nextGaussian() * 3D + 6D);
        }
        LaunchpadAudio.update(
                pad.audio,
                0,
                pad.soyuzStatus == LaunchpadSoyuzBlockEntity.SoyuzStatus.LAUNCHING,
                ModSounds.SOYUZ_READY.get(),
                x,
                y,
                z,
                2F,
                100F,
                1F,
                10);
        float carriage = pad.positions[LaunchpadSoyuzBlockEntity.INDEX_CARRIAGE];
        double carriageDistance = 24D + 20.5D * (1F - carriage);
        double carriageX = x - rot.getStepX() * carriageDistance;
        double carriageZ = z - rot.getStepZ() * carriageDistance;
        if (LaunchpadAudio.update(
                pad.audio,
                1,
                pad.power >= LaunchpadSoyuzBlockEntity.CONSUMPTION
                        && carriage > 0F
                        && carriage < 1F,
                ModSounds.DOOR_GARAGE_MOVE.get(),
                carriageX,
                y,
                carriageZ,
                2F,
                35F,
                1F,
                10)) {
            level.playLocalSound(
                    carriageX,
                    y,
                    carriageZ,
                    ModSounds.DOOR_GARAGE_STOP.get(),
                    SoundSource.BLOCKS,
                    35F,
                    1F,
                    false);
        }
        double rotorDistance = 18D + 20.5D * (1F - carriage);
        double rotorX = x - rot.getStepX() * rotorDistance;
        double rotorZ = z - rot.getStepZ() * rotorDistance;
        float rotor = pad.positions[LaunchpadSoyuzBlockEntity.INDEX_ROTOR];
        if (LaunchpadAudio.update(
                pad.audio,
                2,
                pad.power >= LaunchpadSoyuzBlockEntity.CONSUMPTION && rotor > 0F && rotor < 1F,
                ModSounds.DOOR_WGH_BIG_START.get(),
                rotorX,
                y,
                rotorZ,
                2F,
                50F,
                0.75F,
                10)) {
            level.playLocalSound(
                    rotorX,
                    y,
                    rotorZ,
                    ModSounds.DOOR_WGH_BIG_STOP.get(),
                    SoundSource.BLOCKS,
                    35F,
                    0.75F,
                    false);
        }
    }
}
