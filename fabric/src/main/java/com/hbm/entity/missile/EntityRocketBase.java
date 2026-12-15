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

package com.hbm.entity.missile;

import com.hbm.handler.UnstableFuses;
import com.hbm.interfaces.StoredItems;
import com.hbm.items.SatelliteFrequencyProvider;
import com.hbm.saveddata.satellites.SatelliteDeployment;
import java.util.Arrays;
import java.util.List;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

public abstract class EntityRocketBase extends Entity implements StoredItems {

    protected final ItemStack[] payload;
    protected double acceleration;

    protected EntityRocketBase(
            EntityType<? extends EntityRocketBase> type, Level level, int payloadCapacity) {
        super(type, level);
        payload = new ItemStack[payloadCapacity];
        Arrays.fill(payload, ItemStack.EMPTY);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public void tick() {
        Vec3 motion = getDeltaMovement();
        if (motion.y < 2D) {
            acceleration += 0.00025D;
            motion = new Vec3(motion.x, motion.y + acceleration, motion.z);
            setDeltaMovement(motion);
        }
        xo = xOld = getX();
        yo = yOld = getY();
        zo = zOld = getZ();
        setPos(getX() + motion.x, getY() + motion.y, getZ() + motion.z);
        if (getY() > 600D) {
            if (level() instanceof ServerLevel) deployPayload();
            discard();
        }
    }

    protected void deployPayload() {
        ItemStack part = payload[0];
        if (!part.isEmpty()
                && part.getItem() instanceof SatelliteFrequencyProvider
                && level() instanceof ServerLevel server) {
            SatelliteDeployment.launch(
                    server,
                    part,
                    SatelliteFrequencyProvider.frequency(part),
                    getX(),
                    getY(),
                    getZ());
        }
    }

    public void setSat(ItemStack stack) {
        payload[0] = stack;
        UnstableFuses.changed(this);
    }

    public void setPayload(List<ItemStack> stacks) {
        for (int i = 0; i < stacks.size() && i < payload.length; i++) payload[i] = stacks.get(i);
        UnstableFuses.changed(this);
    }

    @Override
    public void visitStoredItems(Visitor visitor) {
        for (int i = 0; i < payload.length; i++) {
            if (visitor.visit(payload[i]) && payload[i].isEmpty()) payload[i] = ItemStack.EMPTY;
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 500000D;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        List<ItemStack> saved =
                input.read("items", ItemStack.OPTIONAL_CODEC.listOf()).orElse(List.of());
        for (int i = 0; i < saved.size() && i < payload.length; i++) payload[i] = saved.get(i);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.store("items", ItemStack.OPTIONAL_CODEC.listOf(), List.of(payload));
    }
}
