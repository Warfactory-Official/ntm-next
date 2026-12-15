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
import com.hbm.client.render.RenderTextures;
import com.hbm.client.render.WorldRenderPipeline;
import com.hbm.render.util.Vertices;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Quaternionfc;

public final class SatelliteDebrisEffect extends SkyEffect {
    public static final RenderPipeline PIPELINE =
            WorldRenderPipeline.of(
                    RenderPipeline.builder(ParticleRenderTypes.MATRICES_NO_FOG_SNIPPET)
                            .withLocation("pipeline/ntm_sky_debris")
                            .withVertexShader(ParticleRenderTypes.ENTITY_NO_FOG)
                            .withFragmentShader(ParticleRenderTypes.ENTITY_NO_FOG)
                            .withShaderDefine("NO_OVERLAY")
                            .withShaderDefine("NO_CARDINAL_LIGHTING")
                            .withShaderDefine("EMISSIVE")
                            .withShaderDefine("DISCARD_ZERO_ALPHA")
                            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                            .withColorTargetState(
                                    new ColorTargetState(
                                            new BlendFunction(
                                                    BlendFactor.SRC_ALPHA,
                                                    BlendFactor.ONE_MINUS_SRC_ALPHA,
                                                    BlendFactor.ONE,
                                                    BlendFactor.ZERO)))
                            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
                            .withPrimitiveTopology(PrimitiveTopology.QUADS)
                            .withDepthStencilState(
                                    new DepthStencilState(
                                            DepthStencilState.DEFAULT.depthTest(), false))
                            .withCull(false));
    private static final RenderType TYPE =
            RenderType.create(
                    "ntm_sky_debris",
                    RenderSetup.builder(PIPELINE)
                            .withTexture("Sampler0", RenderTextures.WHITE)
                            .createRenderSetup());

    private static final int DARK = 0x404040;
    private static final int LIGHT = 0xFFFFFF;
    private static final float LENGTH = 10F;
    private static final float WIDTH_TAIL = 0.02F;
    private static final float WIDTH_HEAD = 0.25F;
    private static final byte[] CORNERS = {
        1, 1, -1, 1, 1, 1, 0, 1, 1, 0, 1, -1,
        1, -1, -1, 1, -1, 1, 0, -1, 1, 0, -1, -1,
        1, -1, 1, 1, 1, 1, 0, 1, 1, 0, -1, 1,
        1, -1, -1, 1, 1, -1, 0, 1, -1, 0, -1, -1,
        1, 1, 1, 1, 1, -1, 1, -1, -1, 1, -1, 1,
        0, 1, 1, 0, 1, -1, 0, -1, -1, 0, -1, 1
    };

    private final int lifetime;
    private final int burnDelay;

    public SatelliteDebrisEffect(RandomSource random) {
        lifetime = 900 + random.nextInt(300);
        burnDelay = 200 + random.nextInt(200);
    }

    @Override
    public void tick() {
        super.tick();
        if (ticksExisted > lifetime) expire();
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, float interp) {
        double alpha =
                ticksExisted < burnDelay
                        ? 0D
                        : ticksExisted > lifetime - 100
                                ? 1D - (ticksExisted - lifetime + 100) / 100D
                                : (ticksExisted - burnDelay) / (double) burnDelay;
        int a = Mth.clamp((int) (alpha * 255), 0, 255);
        int dark = ARGB.color(a, DARK);
        int light = ARGB.color(a, LIGHT);

        pose.pushPose();
        pose.translate(x(interp), y(interp), z(interp));
        pose.rotate((Quaternionfc) Axis.YP.rotationDegrees(yaw));
        pose.rotate((Quaternionfc) Axis.ZP.rotationDegrees(pitch + 45));
        collector.submitCustomGeometry(
                pose,
                TYPE,
                (p, buf) -> {
                    for (int i = 0; i < CORNERS.length; i += 3) {
                        boolean tail = CORNERS[i] == 1;
                        float width = tail ? WIDTH_TAIL : WIDTH_HEAD;
                        Vertices.emit(
                                buf,
                                p,
                                tail ? LENGTH : 0F,
                                CORNERS[i + 1] * width,
                                CORNERS[i + 2] * width,
                                tail ? dark : light,
                                0F,
                                0F,
                                LightCoordsUtil.FULL_BRIGHT,
                                0F,
                                1F,
                                0F);
                    }
                });
        pose.popPose();
    }
}
