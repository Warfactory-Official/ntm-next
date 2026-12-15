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

package com.hbm.client.render;

import com.hbm.blocks.ModBlocks;
import com.hbm.config.RenderConfig;
import com.hbm.extprop.LivingHazards;
import com.hbm.handler.ImpactWorldHandler;
import com.hbm.util.GameTime;
import com.hbm.util.RegistryUtil;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionfc;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

public final class NTMSkybox {
    private static final Identifier DIGAMMA_STAR =
            RegistryUtil.id("textures/misc/star_digamma.png");
    private static final Identifier LODE_STAR = RegistryUtil.id("textures/misc/star_lode.png");
    private static final Identifier BOBMAZON_SAT =
            RegistryUtil.id("textures/misc/sat_bobmazon.png");

    public static final RenderPipeline IMPACT_STARS =
            RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                    .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withLocation(RegistryUtil.id("pipeline/impact_stars"))
                    .withVertexShader("core/stars")
                    .withFragmentShader("core/stars")
                    .withColorTargetState(
                            new ColorTargetState(
                                    new BlendFunction(
                                            BlendFactor.SRC_ALPHA,
                                            BlendFactor.ONE_MINUS_SRC_ALPHA,
                                            BlendFactor.ONE,
                                            BlendFactor.ZERO)))
                    .withVertexBinding(0, DefaultVertexFormat.POSITION)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .build();
    private static Mode mode = Mode.NONE;
    private static float dustAlpha;
    private static float rainAlpha;
    private static float sunAngle;
    private static boolean renderLodeStar;
    private static long lastStarCheck;
    private static @Nullable GpuBuffer quad;

    private NTMSkybox() {}

    public static void close() {
        if (quad != null) {
            quad.close();
            quad = null;
        }
    }

    public static void extract(ClientLevel level, SkyRenderState state) {
        mode = Mode.NONE;
        if (!RenderConfig.skyboxes || state.skybox != DimensionType.Skybox.OVERWORLD) return;

        float dust = ImpactWorldHandler.getDustForClient(level);
        if (dust > 0 || ImpactWorldHandler.getFireForClient(level) > 0) {
            mode = Mode.IMPACT;
            dustAlpha = Math.max(1 - dust * 2, 0);
            state.rainBrightness *= dustAlpha;
            state.sunriseAndSunsetColor =
                    new Vector4f(
                            state.sunriseAndSunsetColor.x(),
                            state.sunriseAndSunsetColor.y(),
                            state.sunriseAndSunsetColor.z(),
                            0);
        } else if (level.dimension() == Level.OVERWORLD) {
            mode = Mode.CHAINLOADER;
        } else {
            return;
        }
        rainAlpha = state.rainBrightness;
        sunAngle = state.sunAngle;
    }

    public static void clear() {
        mode = Mode.NONE;
    }

    public static boolean impact() {
        return mode == Mode.IMPACT;
    }

    public static boolean lodeStarVisible() {
        return renderLodeStar;
    }

    public static float starAlpha() {
        return rainAlpha;
    }

    public static void poseImpactStars(PoseStack pose, float starAngle) {
        pose.rotate((Quaternionfc) Axis.YP.rotationDegrees(-90.0F));
        pose.rotate((Quaternionfc) Axis.XP.rotation(starAngle));
        pose.rotate((Quaternionfc) Axis.YP.rotationDegrees(-19.0F));
    }

    public static void renderExtras() {
        if (mode == Mode.NONE) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;

        float brightness = Mth.sin(sunAngle * 0.5F);
        brightness *= brightness;
        float starAlpha = mode == Mode.IMPACT ? dustAlpha : 1.0F;
        float satAlpha = mode == Mode.IMPACT ? rainAlpha : 1.0F;
        float lodeSize = 0.5F + player.level().getRandom().nextFloat() * 0.25F;
        PoseStack pose = new PoseStack();

        GpuBufferSlice lode = null;
        if (mode == Mode.CHAINLOADER && renderLodeStar) {
            pose.pushPose();
            pose.rotate((Quaternionfc) Axis.XP.rotationDegrees(-75.0F));
            pose.rotate((Quaternionfc) Axis.YP.rotationDegrees(10.0F));
            lode = transform(pose, lodeSize, 100.0F, 1.0F, 1.0F);
            pose.popPose();
        }

        float digamma = (float) LivingHazards.digamma(player);
        pose.pushPose();
        pose.rotate((Quaternionfc) Axis.YP.rotationDegrees(-90.0F));
        pose.rotate((Quaternionfc) Axis.XP.rotation(sunAngle));
        pose.rotate((Quaternionfc) Axis.XP.rotationDegrees(140.0F));
        pose.rotate((Quaternionfc) Axis.ZP.rotationDegrees(-40.0F));
        var star =
                transform(
                        pose,
                        1.0F + digamma * 0.25F,
                        100.0F - digamma * 2.5F,
                        brightness,
                        starAlpha);
        pose.popPose();

        long now = GameTime.now();
        pose.pushPose();
        pose.rotate((Quaternionfc) Axis.XP.rotationDegrees(-40.0F));
        pose.rotate((Quaternionfc) Axis.YP.rotationDegrees(now % 360_000L / 1000.0F));
        pose.rotate((Quaternionfc) Axis.XP.rotationDegrees(now % 36_000L / 100.0F));
        var satellite = transform(pose, 0.5F, 100.0F, brightness, satAlpha);
        pose.popPose();

        RenderTarget target = mc.gameRenderer.mainRenderTarget();
        var textures = mc.getTextureManager();
        var lodeTexture = lode == null ? null : textures.getTexture(LODE_STAR);
        var starTexture = textures.getTexture(DIGAMMA_STAR);
        var satelliteTexture = textures.getTexture(BOBMAZON_SAT);
        var indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        var vertices = quad();
        var indexBuffer = indices.getBuffer(6);

        try (RenderPass pass =
                RenderSystem.getDevice()
                        .createCommandEncoder()
                        .createRenderPass(
                                () -> "NTM sky sprites",
                                target.getColorTextureView(),
                                Optional.empty(),
                                target.getDepthTextureView(),
                                OptionalDouble.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.CELESTIAL));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setVertexBuffer(0, vertices.slice());
            pass.setIndexBuffer(indexBuffer, indices.type());
            if (lode != null) draw(pass, lodeTexture, lode);
            draw(pass, starTexture, star);
            draw(pass, satelliteTexture, satellite);
        }
    }

    private static GpuBufferSlice transform(
            PoseStack pose, float size, float distance, float brightness, float alpha) {
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.mul(pose.last().pose());
        modelView.translate(0.0F, distance, 0.0F);
        modelView.scale(size, 1.0F, size);
        var transforms =
                RenderSystem.getDynamicUniforms()
                        .writeTransform(
                                new Matrix4f(modelView),
                                new Vector4f(brightness, brightness, brightness, alpha));
        modelView.popMatrix();
        return transforms;
    }

    private static void draw(RenderPass pass, AbstractTexture sprite, GpuBufferSlice transforms) {
        pass.setUniform("DynamicTransforms", transforms);
        pass.setUniform("Sampler0", sprite.getTextureView(), sprite.getSampler());
        pass.drawIndexed(6, 1, 0, 0, 0);
    }

    private static GpuBuffer quad() {
        if (quad == null) {
            try (ByteBufferBuilder bytes =
                    ByteBufferBuilder.exactlySized(
                            4 * DefaultVertexFormat.POSITION_TEX.getVertexSize())) {
                BufferBuilder builder =
                        new BufferBuilder(
                                bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX);
                builder.addVertex(-1.0F, 0.0F, -1.0F).setUv(0.0F, 0.0F);
                builder.addVertex(1.0F, 0.0F, -1.0F).setUv(0.0F, 1.0F);
                builder.addVertex(1.0F, 0.0F, 1.0F).setUv(1.0F, 1.0F);
                builder.addVertex(-1.0F, 0.0F, 1.0F).setUv(1.0F, 0.0F);
                try (MeshData mesh = builder.buildOrThrow()) {
                    quad =
                            RenderSystem.getDevice()
                                    .createBuffer(
                                            () -> "NTM sky sprite quad",
                                            GpuBuffer.USAGE_VERTEX,
                                            mesh.vertexBuffer());
                }
            }
        }
        return quad;
    }

    public static void clientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (!RenderConfig.skyboxes || mc.level == null) return;
        long millis = GameTime.millis();
        if (lastStarCheck + 200 >= millis) return;
        renderLodeStar = false;
        lastStarCheck = millis;

        LocalPlayer player = mc.player;
        if (player == null) return;

        Vec3 from = player.position();
        Vec3 heading = new Vec3(0, 0, -1).xRot((float) Math.toRadians(-15)).scale(25);
        BlockHitResult hit =
                mc.level.clip(
                        new ClipContext(
                                from,
                                from.add(heading),
                                ClipContext.Block.COLLIDER,
                                ClipContext.Fluid.NONE,
                                player));
        renderLodeStar =
                hit.getType() == HitResult.Type.BLOCK
                        && mc.level
                                .getBlockState(hit.getBlockPos())
                                .is(ModBlocks.GLASS_POLARIZED.get());
    }

    private enum Mode {
        NONE,
        CHAINLOADER,
        IMPACT
    }
}
