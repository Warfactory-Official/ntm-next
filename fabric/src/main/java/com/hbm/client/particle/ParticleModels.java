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

import com.hbm.client.render.flywheel.EffectVisuals;
import com.hbm.particle.ParticleDebug;
import com.hbm.util.RegistryUtil;
import dev.engine_room.flywheel.api.material.CardinalLightingMode;
import dev.engine_room.flywheel.api.material.CutoutShader;
import dev.engine_room.flywheel.api.material.LightShader;
import dev.engine_room.flywheel.api.material.Transparency;
import dev.engine_room.flywheel.api.material.WriteMask;
import dev.engine_room.flywheel.api.model.Model;
import dev.engine_room.flywheel.lib.material.CutoutShaders;
import dev.engine_room.flywheel.lib.material.FogShaders;
import dev.engine_room.flywheel.lib.material.LightShaders;
import dev.engine_room.flywheel.lib.material.SimpleCutoutShader;
import dev.engine_room.flywheel.lib.material.SimpleMaterial;
import dev.engine_room.flywheel.lib.model.SingleMeshModel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

public final class ParticleModels {
    private static final CutoutShader EFFECT_RENDERER_CUTOUT =
            new SimpleCutoutShader(RegistryUtil.id("cutout/particle.glsl"));
    private static final CutoutShader ZERO_CUTOUT =
            new SimpleCutoutShader(RegistryUtil.id("cutout/zero.glsl"));
    static final Model LIT = build(ParticleLayers.TRANSLUCENT, true);
    static final Model DEBUG_POWER =
            build(
                    SingleQuadParticle.Layer.OPAQUE,
                    true,
                    ParticleDebug.POWER_TEXTURE,
                    CutoutShaders.ONE_TENTH,
                    LightShaders.NONE);
    static final Model DEBUG_FLUID =
            build(
                    SingleQuadParticle.Layer.OPAQUE,
                    true,
                    ParticleDebug.FLUID_TEXTURE,
                    CutoutShaders.ONE_TENTH,
                    LightShaders.NONE);
    static final Model LIT_PARTICLE_BASE =
            build(
                    ParticleLayers.TRANSLUCENT,
                    true,
                    RegistryUtil.id("textures/particle/particle_base.png"));
    static final Model LIT_DEAD_LEAF =
            build(
                    ParticleLayers.TRANSLUCENT,
                    true,
                    RegistryUtil.id("textures/particle/dead_leaf.png"));
    static final Model MUKE_CLOUD =
            build(
                    ParticleLayers.ADDITIVE,
                    true,
                    RegistryUtil.id("textures/particle/explosion.png"));
    static final Model MUKE_CLOUD_BALEFIRE =
            build(
                    ParticleLayers.ADDITIVE,
                    true,
                    RegistryUtil.id("textures/particle/explosion_bf.png"));
    static final Model RBMK_STEAM =
            new SingleMeshModel(
                    AdditiveParticleModels.RBMK_QUAD,
                    SimpleMaterial.builder()
                            .texture(RegistryUtil.id("textures/particle/rbmk_jet_steam.png"))
                            .mipmap(false)
                            .useOverlay(false)
                            .useLight(false)
                            .transparency(Transparency.ORDER_INDEPENDENT)
                            .writeMask(WriteMask.COLOR)
                            .cutout(ZERO_CUTOUT)
                            .light(LightShaders.NONE)
                            .ambientOcclusion(false)
                            .cardinalLightingMode(CardinalLightingMode.OFF)
                            .backfaceCulling(true)
                            .fog(FogShaders.NONE)
                            .build());
    static final Model UNLIT = build(ParticleLayers.TRANSLUCENT, false);
    public static final Model ADDITIVE = build(ParticleLayers.ADDITIVE, false);
    static final Model ADDITIVE_NO_FOG = build(ParticleLayers.ADDITIVE_NO_FOG, false);

    private ParticleModels() {}

    static Model texturedLit(Identifier texture) {
        return build(ParticleLayers.TRANSLUCENT, true, texture);
    }

    public static void initModels() {}

    private static Model build(SingleQuadParticle.Layer layer, boolean worldLit) {
        return build(layer, worldLit, TextureAtlas.LOCATION_PARTICLES);
    }

    private static Model build(
            SingleQuadParticle.Layer layer, boolean worldLit, Identifier texture) {
        return build(layer, worldLit, texture, EFFECT_RENDERER_CUTOUT);
    }

    private static Model build(
            SingleQuadParticle.Layer layer,
            boolean worldLit,
            Identifier texture,
            CutoutShader cutout) {
        return build(
                layer, worldLit, texture, cutout, worldLit ? LightShaders.FLAT : LightShaders.NONE);
    }

    private static Model build(
            SingleQuadParticle.Layer layer,
            boolean worldLit,
            Identifier texture,
            CutoutShader cutout,
            LightShader lightShader) {
        boolean additive =
                layer == ParticleLayers.ADDITIVE || layer == ParticleLayers.ADDITIVE_NO_FOG;
        boolean opaque = layer == SingleQuadParticle.Layer.OPAQUE;
        return new SingleMeshModel(
                FogQuadMesh.INSTANCE,
                SimpleMaterial.builder()
                        .texture(texture)
                        .mipmap(false)
                        .useOverlay(false)
                        .transparency(
                                opaque
                                        ? Transparency.OPAQUE
                                        : additive
                                                ? Transparency.ORDER_INDEPENDENT_ADDITIVE
                                                : Transparency.ORDER_INDEPENDENT)
                        .writeMask(opaque ? WriteMask.COLOR_DEPTH : WriteMask.COLOR)
                        .cutout(additive ? CutoutShaders.OFF : cutout)
                        .light(lightShader)
                        .useLight(worldLit)
                        .ambientOcclusion(false)
                        .cardinalLightingMode(CardinalLightingMode.OFF)
                        .backfaceCulling(opaque)
                        .fog(
                                layer == ParticleLayers.ADDITIVE_NO_FOG
                                        ? FogShaders.NONE
                                        : additive ? EffectVisuals.FADE : FogShaders.LINEAR)
                        .build());
    }
}
