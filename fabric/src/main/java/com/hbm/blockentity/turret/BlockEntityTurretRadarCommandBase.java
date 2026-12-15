/*
 * SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
 * SPDX-FileCopyrightText: Contributors to Hbm's Nuclear Tech Mod
 * SPDX-License-Identifier: LGPL-3.0-only
 *
 * Copyright (C) 2026 movblock. All rights reserved.
 * Copyright (C) Contributors to Hbm's Nuclear Tech Mod. All rights reserved.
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

package com.hbm.blockentity.turret;

import com.hbm.api.block.RadarCommandHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public abstract class BlockEntityTurretRadarCommandBase extends TurretBaseNTBlockEntity
        implements RadarCommandHandler {

    private @Nullable Entity radarTarget;

    protected BlockEntityTurretRadarCommandBase(
            BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public boolean strike(@Nullable Entity designated) {
        if (target != null || !isOn || designated == null || !designated.isAlive()) return false;
        if (!entityAcceptableTarget(designated) || !entityInLOS(designated, true)) return false;
        Vec3 at = getEntityPos(designated);
        if (at.distanceTo(getTurretPos()) > getDetectorRange() * 4) {
            turnTowards(at);
            return true;
        }
        target = designated;
        radarTarget = designated;
        return true;
    }

    @Override
    public boolean strikeAt(int x, int y, int z) {
        if (!isOn) return false;
        turnTowards(new Vec3(x, y, z));
        return true;
    }

    @Override
    public boolean entityInLOS(Entity entity) {
        return entityInLOS(entity, entity == radarTarget);
    }

    @Override
    public void tickServer() {
        super.tickServer();
        if (target != radarTarget) radarTarget = null;
    }
}
