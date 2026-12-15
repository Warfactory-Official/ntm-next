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

package com.hbm.entity.logic;

import com.hbm.NuclearTech;
import com.hbm.advancement.AwardRegions;
import com.hbm.advancement.DetonationTrigger;
import com.hbm.advancement.HbmCriteria;
import com.hbm.api.explosion.NukeDetonations;
import com.hbm.config.BombConfig;
import com.hbm.config.HbmConfig;
import com.hbm.config.RuntimeConfig;
import com.hbm.data.ExplosionData;
import com.hbm.entity.ModEntities;
import com.hbm.entity.effect.FalloutRainEntity;
import com.hbm.explosion.ExplosionNukeRayParallelized;
import com.hbm.explosion.NuclearShockwave;
import com.hbm.handler.threading.BombForkJoinPool;
import com.hbm.interfaces.ExplosionRay;
import com.hbm.saveddata.satellites.RadiationBursts;
import com.hbm.util.ContaminationUtil;
import com.hbm.util.SectionGeneration;
import java.util.UUID;
import java.util.concurrent.ForkJoinPool;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public class NukeExplosionMK5Entity extends ExplosionChunkloadingEntity
        implements BombForkJoinPool.IJobCancellable {

    private int strength;
    private int radius;
    private int algorithm;
    private boolean fallout = true;
    private int falloutAdd = 0;
    private @Nullable Block falloutLayer;

    private ExplosionRay explosion;
    private boolean initialized = false;
    private boolean generationHeld;
    private ForkJoinPool generationPool;
    private long explosionStartNanos;

    private UUID detonator;

    public NukeExplosionMK5Entity(EntityType<? extends NukeExplosionMK5Entity> type, Level level) {
        super(type, level);
    }

    public static NukeExplosionMK5Entity statFac(Level level, int r, double x, double y, double z) {
        if (!level.isClientSide() && ((RuntimeConfig) HbmConfig.RUNTIME).extendedLogging()) {
            NuclearTech.LOGGER.info(
                    "[NUKE] Initialized explosion at {} / {} / {} with strength {}!", x, y, z, r);
        }
        if (r == 0) r = 25;

        NukeExplosionMK5Entity mk5 =
                new NukeExplosionMK5Entity(ModEntities.NUKE_EXPLOSION_MK5.get(), level);
        mk5.strength = 2 * r;
        mk5.radius = r;
        mk5.algorithm = BombConfig.explosionAlgorithm;
        mk5.setPos(x, y, z);
        if (ExplosionData.DISABLE_NUCLEAR.get()) mk5.fallout = false;
        return mk5;
    }

    public int getRadius() {
        return radius;
    }

    public static NukeExplosionMK5Entity statFacNoRad(
            Level level, int r, double x, double y, double z) {
        NukeExplosionMK5Entity mk5 = statFac(level, r, x, y, z);
        mk5.fallout = false;
        return mk5;
    }

    public NukeExplosionMK5Entity setDetonator(Entity detonator) {
        if (detonator instanceof Player) this.detonator = detonator.getUUID();
        return this;
    }

    public NukeExplosionMK5Entity moreFallout(int fallout) {
        this.falloutAdd = fallout;
        return this;
    }

    public NukeExplosionMK5Entity falloutLayer(Block layer) {
        this.falloutLayer = layer;
        return this;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            discard();
            return;
        }

        if (strength == 0) {
            discard();
            return;
        }

        AwardRegions.inLevel(
                (ServerLevel) level(), p -> HbmCriteria.detonation(p, DetonationTrigger.Kind.NUKE));

        double r2 = this.radius * 2.0D;
        NuclearShockwave.sweep(level(), getX(), getY(), getZ(), r2);

        if (initialized && fallout && tickCount < 10 && strength >= 75) {
            ContaminationUtil.radiate(
                    level(), getX(), getY(), getZ(), radius * 2, 2_500_000F / (tickCount * 5 + 1));
        }

        if (!initialized) {
            explosionStartNanos = System.nanoTime();
            generationPool = BombForkJoinPool.acquire();
            BombForkJoinPool.register(generationPool, level().dimension().identifier(), this);
            try {
                SectionGeneration.acquire();
                generationHeld = true;
                explosion =
                        new ExplosionNukeRayParallelized(
                                level(), getX(), getY(), getZ(), strength, radius, algorithm);
            } catch (RuntimeException | Error cause) {
                discard();
                throw cause;
            }
            explosion.setDetonator(detonator);
            if (level() instanceof ServerLevel server) {
                RadiationBursts.report(server, RadiationBursts.Intensity.HIGH, getX(), getZ());
                NukeDetonations.detonated(server, getX(), getZ(), radius);
            }
            initialized = true;
        }

        if (explosion.hasFailed()) {
            discard();
        } else if (!explosion.isComplete()) {
            explosion.update(BombConfig.mk5);
        } else {
            if (((RuntimeConfig) HbmConfig.RUNTIME).extendedLogging()) {
                NuclearTech.LOGGER.info(
                        "[NUKE] Explosion complete. Time elapsed: {}ms",
                        (System.nanoTime() - explosionStartNanos) / 1_000_000L);
            }
            spawnFallout();
            discard();
        }
    }

    private void spawnFallout() {
        if (!fallout) return;
        int falloutScale =
                Math.max(
                        1,
                        (int) (radius * 2.5 + falloutAdd)
                                * ExplosionData.FALLOUT_RANGE.get()
                                / 100);
        FalloutRainEntity rain =
                FalloutRainEntity.statFac(level(), falloutScale, getX(), getY(), getZ());
        if (falloutLayer != null) rain.falloutLayer(falloutLayer);
        if (level().addFreshEntity(rain) && !rain.isRemoved()) rain.holdGenerationTracking();
    }

    @Override
    protected @Nullable BoundingBox rewrittenBounds() {
        if (explosion == null) return null;
        int x = Mth.floor(getX()), y = Mth.floor(getY()), z = Mth.floor(getZ());
        int reach = radius + 1;
        return new BoundingBox(x - reach, y - reach, z - reach, x + reach, y + reach, z + reach);
    }

    @Override
    public void remove(RemovalReason reason) {
        try {
            if (explosion != null) explosion.cancel();
        } finally {
            if (generationHeld) {
                generationHeld = false;
                SectionGeneration.release();
            }
            if (generationPool != null) {
                BombForkJoinPool.unregister(generationPool, level().dimension().identifier(), this);
                BombForkJoinPool.release(generationPool);
                generationPool = null;
            }
            super.remove(reason);
        }
    }

    @Override
    public void cancelJob() {
        ServerLevel server = (ServerLevel) level();
        if (server.getServer().isSameThread()) discard();
        else server.getServer().execute(this::discard);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        radius = input.getIntOr("radius", 0);
        strength = input.getIntOr("strength", 0);
        algorithm = Math.max(1, input.getIntOr("algorithm", BombConfig.explosionAlgorithm));
        fallout = input.getBooleanOr("fallout", true);
        detonator = input.read("detonator", UUIDUtil.CODEC).orElse(null);
        falloutLayer =
                input.read("fallout_layer", BuiltInRegistries.BLOCK.byNameCodec()).orElse(null);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("radius", radius);
        output.putInt("strength", strength);
        output.putInt("algorithm", algorithm);
        output.putBoolean("fallout", fallout);
        if (detonator != null) output.store("detonator", UUIDUtil.CODEC, detonator);
        if (falloutLayer != null)
            output.store("fallout_layer", BuiltInRegistries.BLOCK.byNameCodec(), falloutLayer);
    }
}
