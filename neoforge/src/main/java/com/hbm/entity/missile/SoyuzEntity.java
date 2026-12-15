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

import com.hbm.advancement.DetonationTrigger;
import com.hbm.advancement.HbmCriteria;
import com.hbm.client.ClientEffects;
import com.hbm.entity.ModEntities;
import com.hbm.explosion.BlastDebris;
import com.hbm.items.ModItems;
import com.hbm.items.SatelliteFrequencyProvider;
import com.hbm.lib.ModDamageTypes;
import com.hbm.saveddata.satellites.SatelliteDeployment;
import com.hbm.sound.ModSounds;
import com.hbm.sound.WorldSounds;
import com.hbm.util.ChunkUtil;
import java.util.List;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

public class SoyuzEntity extends EntityRocketBase {

    private static final EntityDataAccessor<Integer> SKIN =
            SynchedEntityData.defineId(SoyuzEntity.class, EntityDataSerializers.INT);
    public int mode;
    public int targetX;
    public int targetZ;
    private boolean memed;

    public SoyuzEntity(EntityType<? extends SoyuzEntity> type, Level level) {
        super(type, level, 18);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SKIN, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel server) {
            List<Entity> list =
                    level().getEntities(
                                    this,
                                    new AABB(
                                            getX() - 5D,
                                            getY() - 15D,
                                            getZ() - 5D,
                                            getX() + 5D,
                                            getY(),
                                            getZ() + 5D));
            for (Entity entity : list) {
                if (entity.isSpectator()) continue;
                entity.igniteForSeconds(15);
                entity.hurtServer(
                        server, level().damageSources().source(ModDamageTypes.EXHAUST), 100F);
                if (entity instanceof Player) {
                    if (!memed) {
                        memed = true;
                        WorldSounds.play(
                                level(),
                                null,
                                getX(),
                                getY(),
                                getZ(),
                                ModSounds.ALARM_SOYUZED.get(),
                                SoundSource.NEUTRAL,
                                100.0F,
                                1.0F);
                    }
                    if (entity instanceof ServerPlayer player) {
                        HbmCriteria.detonation(player, DetonationTrigger.Kind.SOYUZ_EXHAUST);
                    }
                }
            }
        } else {
            spawnExhaust(getX(), getY(), getZ());
            spawnExhaust(getX() + 2.75D, getY(), getZ());
            spawnExhaust(getX() - 2.75D, getY(), getZ());
            spawnExhaust(getX(), getY(), getZ() + 2.75D);
            spawnExhaust(getX(), getY(), getZ() - 2.75D);
        }
    }

    private void spawnExhaust(double x, double y, double z) {
        double width = random.nextDouble() * 0.25D - 0.5D;
        ClientEffects.spawnRocketFlame(
                level(),
                x + random.nextGaussian() * width,
                y,
                z + random.nextGaussian() * width,
                1F,
                0D,
                -0.75D + random.nextDouble() * 0.5D,
                0D,
                300 + random.nextInt(50));
    }

    @Override
    protected void deployPayload() {
        if (mode == 0) {
            ItemStack part = payload[0];
            if (!part.isEmpty()) {
                if (part.is(ModItems.FLAME_PONY.get())) {
                    BlastDebris.tracers(level(), getX(), getY(), getZ(), 25);
                    for (Player player : level().players()) {
                        if (player instanceof ServerPlayer serverPlayer && !player.isSpectator())
                            HbmCriteria.orbit(serverPlayer, part);
                    }
                }
                if (part.getItem() instanceof SatelliteFrequencyProvider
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
        }
        if (mode == 1) {
            SoyuzCapsule capsule = new SoyuzCapsule(ModEntities.SOYUZ_CAPSULE.get(), level());
            capsule.cargo = payload;
            capsule.skin = getSkin();
            capsule.setPos(targetX + 0.5D, 600D, targetZ + 0.5D);
            if (level() instanceof ServerLevel server) {
                ChunkUtil.loadForEntity(server, new ChunkPos(targetX >> 4, targetZ >> 4));
            }
            level().addFreshEntity(capsule);
        }
    }

    public void setSkin(int skin) {
        entityData.set(SKIN, skin);
    }

    public int getSkin() {
        return entityData.get(SKIN);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setSkin(input.getIntOr("skin", 0));
        targetX = input.getIntOr("targetX", targetX);
        targetZ = input.getIntOr("targetZ", targetZ);
        mode = input.getIntOr("mode", mode);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("skin", getSkin());
        output.putInt("targetX", targetX);
        output.putInt("targetZ", targetZ);
        output.putInt("mode", mode);
    }
}
