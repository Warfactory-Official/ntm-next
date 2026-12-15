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

package com.hbm.client.render.sky;

import com.hbm.client.render.ParticleRenderTypes;
import com.hbm.main.ResourceManager;
import com.hbm.render.util.Vertices;
import com.hbm.util.RegistryUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;

public final class SatelliteExplosionEffect extends SkyEffect {

    private static final Identifier FLASH = RegistryUtil.id("textures/particle/flare.png");

    @Override
    public void tick() {
        super.tick();
        if (ticksExisted >= 200) expire();
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, float interp) {
        float age = ticksExisted + interp;
        double waveSize = age / 200D * 15;
        double flashSize = 15D - age / 100F;
        double arcSize = age / 2.5D + 10;
        int wave = white(0.5F * (1F - age / 200F));
        int flash = white(1F - age / 200F);
        int arc = white(1F - age / 40F);

        var later = collector.order(1);
        pose.pushPose();
        pose.translate(x(interp), y(interp), z(interp));
        later.submitCustomGeometry(
                pose,
                ParticleRenderTypes.flashNoFog(ResourceManager.shockwave_tex),
                (p, buf) -> square(buf, p, 0F, (float) waveSize, wave));
        later.submitCustomGeometry(
                pose,
                ParticleRenderTypes.flashNoFog(FLASH),
                (p, buf) -> {
                    square(buf, p, -1F, (float) flashSize, flash);
                    square(buf, p, -1F, (float) arcSize, arc);
                });
        pose.popPose();
    }

    private static int white(float alpha) {
        return ARGB.color(Mth.clamp((int) (alpha * 255F), 0, 255), 0xFFFFFF);
    }

    private static void square(
            VertexConsumer buf, PoseStack.Pose pose, float y, float size, int color) {
        int light = LightCoordsUtil.FULL_BRIGHT;
        Vertices.emit(buf, pose, -size, y, -size, color, 0F, 0F, light, 0F, 1F, 0F);
        Vertices.emit(buf, pose, size, y, -size, color, 1F, 0F, light, 0F, 1F, 0F);
        Vertices.emit(buf, pose, size, y, size, color, 1F, 1F, light, 0F, 1F, 0F);
        Vertices.emit(buf, pose, -size, y, size, color, 0F, 1F, light, 0F, 1F, 0F);
    }
}
