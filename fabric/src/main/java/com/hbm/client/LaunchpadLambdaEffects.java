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

import com.hbm.blockentity.machine.BlockEntityLaunchpadLambda;
import com.hbm.items.machine.CassetteItem;
import com.hbm.particle.CoolingTowerParticleOptions;
import com.hbm.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;

public final class LaunchpadLambdaEffects {

    private LaunchpadLambdaEffects() {}

    public static void tick(BlockEntityLaunchpadLambda pad) {
        var level = pad.getLevel();
        var pos = pad.getBlockPos();
        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 3D;
        double z = pos.getZ() + 0.5D;
        boolean stopSound =
                Math.abs(
                                pad.positions[BlockEntityLaunchpadLambda.INDEX_ERECTOR]
                                        - pad.prevPositions[
                                                BlockEntityLaunchpadLambda.INDEX_ERECTOR])
                        <= 5F;
        if (pad.erected
                && pad.hasOxidizer()
                && Minecraft.getInstance().player.distanceToSqr(x, pos.getY() + 2D, z)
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
            double steamX = x + level.getRandom().nextGaussian() * 0.25D;
            double steamZ = z + level.getRandom().nextGaussian() * 0.25D;
            for (int i = 0; i < 3; i++) {
                level.addParticle(steam, true, false, steamX, pos.getY() + 2D, steamZ, 0D, 0D, 0D);
            }
        }
        if (LaunchpadAudio.update(
                        pad.audio,
                        0,
                        pad.syncPositions[BlockEntityLaunchpadLambda.INDEX_DOORS] > 0F
                                && pad.syncPositions[BlockEntityLaunchpadLambda.INDEX_DOORS] < 3F,
                        ModSounds.DOOR_GARAGE_MOVE.get(),
                        x,
                        y,
                        z,
                        2F,
                        35F,
                        1F,
                        10)
                && stopSound) {
            level.playLocalSound(
                    x, y, z, ModSounds.DOOR_GARAGE_STOP.get(), SoundSource.BLOCKS, 35F, 1F, false);
        }
        if (LaunchpadAudio.update(
                        pad.audio,
                        1,
                        !pad.finishedMoving(BlockEntityLaunchpadLambda.INDEX_ERECTOR)
                                && pad.wasMoving(BlockEntityLaunchpadLambda.INDEX_ERECTOR),
                        ModSounds.DOOR_WGH_START.get(),
                        x,
                        y,
                        z,
                        2F,
                        35F,
                        1F,
                        10)
                && stopSound) {
            boolean center = pad.target[BlockEntityLaunchpadLambda.INDEX_ERECTOR] == 25F;
            level.playLocalSound(
                    x,
                    y,
                    z,
                    (center ? ModSounds.DOOR_WGH_BIG_STOP : ModSounds.DOOR_WGH_STOP).get(),
                    SoundSource.BLOCKS,
                    25F,
                    center ? 0.5F : 1F,
                    false);
        }
        if (LaunchpadAudio.update(
                        pad.audio,
                        2,
                        pad.syncPositions[BlockEntityLaunchpadLambda.INDEX_ROTOR] > 0F
                                && pad.syncPositions[BlockEntityLaunchpadLambda.INDEX_ROTOR] < 180F,
                        ModSounds.DOOR_WGH_BIG_START.get(),
                        x,
                        y + 12D,
                        z,
                        2F,
                        35F,
                        0.75F,
                        10)
                && stopSound) {
            level.playLocalSound(
                    x,
                    y + 12D,
                    z,
                    ModSounds.DOOR_WGH_BIG_STOP.get(),
                    SoundSource.BLOCKS,
                    25F,
                    0.75F,
                    false);
        }
        LaunchpadAudio.update(
                pad.audio,
                3,
                pad.countdown > 0,
                ModSounds.SIREN_TRACK[CassetteItem.TrackType.SIREN.ordinal()].get(),
                x,
                y,
                z,
                10F,
                50F,
                1F,
                20);
        if (pad.wasMoving(BlockEntityLaunchpadLambda.INDEX_CLAMPS)
                && pad.positions[BlockEntityLaunchpadLambda.INDEX_CLAMPS] == 90F) {
            level.playLocalSound(
                    x,
                    pos.getY() + 12D,
                    z,
                    ModSounds.DOOR_SLIDING_SEAL_STOP.get(),
                    SoundSource.BLOCKS,
                    25F,
                    0.75F,
                    false);
        }
    }
}
