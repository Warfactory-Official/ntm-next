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

package com.hbm.particle;

import com.hbm.client.particle.QuadParticleVisual;
import com.hbm.client.particle.VisualParticle;
import com.hbm.util.RegistryUtil;
import dev.engine_room.flywheel.api.visual.EffectVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

public final class ParticleDebug extends Particle implements QuadParticle, VisualParticle {
    public static final ParticleRenderType POWER_GROUP =
            new ParticleRenderType("hbm:debug_power", "HDP");
    public static final ParticleRenderType FLUID_GROUP =
            new ParticleRenderType("hbm:debug_fluid", "HDF");
    public static final Identifier POWER_TEXTURE =
            RegistryUtil.id("textures/particle/debug_power.png");
    public static final Identifier FLUID_TEXTURE =
            RegistryUtil.id("textures/particle/debug_fluid.png");
    private final boolean fluid;
    private final int color;
    private @Nullable VisualizationManager visualManager;

    public ParticleDebug(
            ClientLevel level, double x, double y, double z, double mx, double my, double mz) {
        this(level, x, y, z, mx, my, mz, false, 0xFFFFFF);
    }

    public ParticleDebug(
            ClientLevel level,
            double x,
            double y,
            double z,
            double mx,
            double my,
            double mz,
            int color) {
        this(level, x, y, z, mx, my, mz, true, color);
    }

    private ParticleDebug(
            ClientLevel level,
            double x,
            double y,
            double z,
            double mx,
            double my,
            double mz,
            boolean fluid,
            int color) {
        super(level, x, y, z);
        this.fluid = fluid;
        this.color = color;
        lifetime = 10;
        xd = mx;
        yd = my;
        zd = mz;
        hasPhysics = false;
    }

    @Override
    public float size(float partialTick) {
        return 0.05F;
    }

    @Override
    public int argb(float partialTick) {
        return 0xFF000000 | color & 0xFFFFFF;
    }

    @Override
    public int light(float partialTick) {
        return 240;
    }

    @Override
    public double interpX(float partialTick) {
        return xo + (x - xo) * partialTick;
    }

    @Override
    public double interpY(float partialTick) {
        return yo + (y - yo) * partialTick;
    }

    @Override
    public double interpZ(float partialTick) {
        return zo + (z - zo) * partialTick;
    }

    @Override
    public ClientLevel level() {
        return level;
    }

    @Override
    public @Nullable VisualizationManager visualManager() {
        return visualManager;
    }

    @Override
    public void visualManager(@Nullable VisualizationManager manager) {
        visualManager = manager;
    }

    @Override
    public EffectVisual<?> visualize(VisualizationContext context, float partialTick) {
        return QuadParticleVisual.debug(context, this, partialTick, fluid);
    }

    @Override
    public ParticleRenderType getGroup() {
        return fluid ? FLUID_GROUP : POWER_GROUP;
    }
}
