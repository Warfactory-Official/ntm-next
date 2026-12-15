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

package com.hbm.client.particle;

import com.hbm.particle.RocketFlameColor;
import dev.engine_room.flywheel.api.visual.Effect;
import dev.engine_room.flywheel.api.visual.EffectVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import net.minecraft.world.level.Level;

public final class RocketFlameEffect implements Effect {

    private static final double DRAG = 0.91D;

    final double spawnX, spawnY, spawnZ;
    final float baseScale;
    final int maxAge;
    final RocketFlameColor color;
    private final Level level;
    private double x, y, z;
    private double prevX, prevY, prevZ;
    private double vx, vy, vz;
    int age;

    public RocketFlameEffect(
            Level level,
            double x,
            double y,
            double z,
            float baseScale,
            double vx,
            double vy,
            double vz,
            int maxAge,
            RocketFlameColor color) {
        this.level = level;
        this.spawnX = x;
        this.spawnY = y;
        this.spawnZ = z;
        this.x = this.prevX = x;
        this.y = this.prevY = y;
        this.z = this.prevZ = z;
        this.vx = vx;
        this.vy = vy;
        this.vz = vz;
        this.baseScale = baseScale;
        this.maxAge = maxAge;
        this.color = color;
    }

    @Override
    public Level level() {
        return level;
    }

    @Override
    public EffectVisual<?> visualize(VisualizationContext ctx, float partialTick) {
        return new RocketFlameVisual(ctx, this);
    }

    void tick() {
        prevX = x;
        prevY = y;
        prevZ = z;

        age++;
        if (expired()) return;

        vx *= DRAG;
        vy *= DRAG;
        vz *= DRAG;

        x += vx;
        y += vy;
        z += vz;
    }

    double interpX(float partialTick) {
        return prevX + (float) (0.25 * baseScale) + (x - prevX) * partialTick;
    }

    double interpY(float partialTick) {
        return prevY + (y - prevY) * partialTick;
    }

    double interpZ(float partialTick) {
        return prevZ + (float) (0.25 * baseScale) + (z - prevZ) * partialTick;
    }

    boolean expired() {
        return age >= maxAge;
    }
}
