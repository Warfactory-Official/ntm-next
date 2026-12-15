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

package com.hbm.saveddata.satellites;

import com.hbm.items.ModItems;
import com.hbm.particle.helper.ParticleCreators;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

public class AsatSatellite extends Satellite {

    public static final MapCodec<AsatSatellite> CODEC =
            RecordCodecBuilder.mapCodec(
                    i ->
                            i.group(
                                            Codec.INT
                                                    .optionalFieldOf("missilesLoaded", 0)
                                                    .forGetter(sat -> sat.missilesLoaded))
                                    .apply(i, AsatSatellite::new));

    public int missilesLoaded;

    public AsatSatellite() {
        this(0);
    }

    private AsatSatellite(int missilesLoaded) {
        this.missilesLoaded = missilesLoaded;
    }

    @Override
    public SatelliteType kind() {
        return SatelliteType.ASAT;
    }

    @Override
    public List<Component> info(ServerLevel level) {
        return List.of(
                kind().stationName(),
                Component.translatable("satellite.missilesLoaded", missilesLoaded));
    }

    @Override
    public void receivePart(ServerLevel level, ItemStack part) {
        if (part.is(ModItems.SATELLITE_ASAT_AMMO.get()))
            missilesLoaded = Mth.clamp(missilesLoaded + 2, 0, 4);
    }

    @Override
    protected void kindCommand(ServerLevel level, String[] tokens) {
        switch (tokens[0]) {
            case "getmissilecount" -> reply(Integer.toString(missilesLoaded));
            case "fire" -> {
                if (tokens.length == 2) fire(level, tokens[1]);
            }
            default -> {}
        }
    }

    private void fire(ServerLevel level, String target) {
        if (missilesLoaded <= 0) {
            reply("NO AMMO");
            return;
        }
        var registry = registry();
        var frequency = registry.frequencyAt(target);
        if (frequency.isPresent()
                && registry.getSatFromFreq(frequency.getAsInt()).trackable()
                && (level.getRandom().nextBoolean() || target.equals(positionData()))) {
            registry.descend(frequency.getAsInt());
            ParticleCreators.asat(registry.level());
            reply("TARGET DESTROYED");
        } else {
            reply("TARGET MISSED");
        }
        missilesLoaded--;
        changed();
    }
}
