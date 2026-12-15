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

package com.hbm.mixin.compat.iris;

import com.hbm.client.render.TracerRibbon;
import com.hbm.client.render.WeaponRenderTypes;
import com.hbm.client.render.WorldRenderPipeline;
import com.hbm.client.render.iris.NativeShaderSources;
import com.hbm.client.render.iris.OwnedPrograms;
import com.hbm.client.render.iris.RibbonCompiler;
import com.hbm.client.render.iris.WorldShaderCompiler;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import dev.engine_room.flywheel.iris.compile.ContractProgram;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.gl.blending.AlphaTestFunction;
import net.irisshaders.iris.gl.blending.AlphaTests;
import net.irisshaders.iris.gl.state.FogMode;
import net.irisshaders.iris.gl.state.ShaderAttributeInputs;
import net.irisshaders.iris.pathways.HandRenderer;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPhase;
import net.irisshaders.iris.pipeline.programs.ExtendedShader;
import net.irisshaders.iris.pipeline.programs.ShaderCreator;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.pipeline.programs.ShaderSupplier;
import net.irisshaders.iris.pipeline.transform.Patch;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.samplers.PackSamplers;
import net.irisshaders.iris.samplers.SamplerHeapLayout;
import net.irisshaders.iris.shaderpack.loading.ProgramId;
import net.irisshaders.iris.shaderpack.programs.ProgramFallbackResolver;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.targets.WorldRenderTargets;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = IrisRenderingPipeline.class, remap = false)
public abstract class MixinIrisRenderingPipeline implements OwnedPrograms {
    @Unique
    private static final Set<WorldRenderingPhase> SKY_PHASES =
            EnumSet.of(
                    WorldRenderingPhase.CUSTOM_SKY,
                    WorldRenderingPhase.SKY,
                    WorldRenderingPhase.SUNSET,
                    WorldRenderingPhase.SUN,
                    WorldRenderingPhase.MOON,
                    WorldRenderingPhase.STARS,
                    WorldRenderingPhase.VOID);

    @Unique private static final String NATIVE = "hbm_native";
    @Unique private static final String NATIVE_SHADOW = "hbm_native_shadow";

    @Unique
    private static final List<ContractProgram> CONTRACTS =
            List.of(
                    ContractProgram.GBUFFERS_NATIVE_ADDITIVE,
                    ContractProgram.GBUFFERS_NATIVE_ADDITIVE_COLOR);

    @Shadow @Final private ProgramFallbackResolver resolver;
    @Shadow @Final private Set<ExtendedShader> loadedShaders;
    @Shadow @Final private PackSamplers packSamplers;
    @Shadow @Final private WorldRenderTargets worldTargets;
    @Unique private ProgramSet hbm$programSet;
    @Unique private ExtendedShader hbm$litRibbon;
    @Unique private ExtendedShader hbm$emissiveRibbon;
    @Unique private ExtendedShader hbm$emissiveNoFogRibbon;
    @Unique private ExtendedShader[] hbm$programs = new ExtendedShader[0];

    @Inject(
            method = "<init>",
            at =
                    @At(
                            value = "FIELD",
                            opcode = Opcodes.PUTFIELD,
                            shift = At.Shift.AFTER,
                            target =
                                    "Lnet/irisshaders/iris/pipeline/IrisRenderingPipeline;worldTargets:Lnet/irisshaders/iris/targets/WorldRenderTargets;"))
    private void hbm$discover(ProgramSet programSet, CallbackInfo ci) {
        hbm$programSet = programSet;
        worldTargets.register(
                NATIVE,
                new int[] {0},
                List.of(WorldRenderTargets.Phase.OPAQUE, WorldRenderTargets.Phase.TRANSLUCENT));
        worldTargets.register(
                NATIVE_SHADOW, new int[] {0}, List.of(WorldRenderTargets.Phase.SHADOW));
        for (ContractProgram contract : CONTRACTS) {
            ProgramSource source =
                    ((dev.engine_room.flywheel.iris.compile.ContractProgramSet) (programSet))
                            .flywheel$contractSource(contract);
            if (source != null)
                worldTargets.register(
                        hbm$contractName(contract),
                        source.getDirectives().getDrawBuffers(),
                        List.of(
                                WorldRenderTargets.Phase.OPAQUE,
                                WorldRenderTargets.Phase.TRANSLUCENT));
        }
        for (int unit = 0; unit < 3; unit++)
            packSamplers.register(SamplerHeapLayout.Type.SAMPLER2D, "world/texture/" + unit, true);
    }

    @Unique
    private static String hbm$contractName(ContractProgram contract) {
        return "hbm_" + contract.sourceName;
    }

    @Shadow
    protected abstract ShaderSupplier createShader(
            String name,
            ShaderKey key,
            ProgramSource source,
            ProgramId programId,
            AlphaTest alpha,
            VertexFormat format,
            FogMode fog,
            boolean intensity,
            boolean fullbright,
            boolean glint,
            boolean text,
            boolean ie,
            Patch patch)
            throws IOException;

    @Shadow
    protected abstract ShaderSupplier createShadowShader(
            String name,
            ShaderKey key,
            ProgramSource source,
            ProgramId programId,
            AlphaTest alpha,
            VertexFormat format,
            boolean intensity,
            boolean fullbright,
            boolean text,
            boolean ie,
            Patch patch)
            throws IOException;

    @Override
    public ExtendedShader hbm$ribbon(RenderPipeline pipeline) {
        boolean fullbright = pipeline != WeaponRenderTypes.TRACER_PIPELINE;
        boolean fog = pipeline != WeaponRenderTypes.TRACER_FULLBRIGHT_NO_FOG_PIPELINE;
        ExtendedShader cached =
                !fog ? hbm$emissiveNoFogRibbon : fullbright ? hbm$emissiveRibbon : hbm$litRibbon;
        if (cached != null) return cached;
        ShaderKey key = fullbright ? ShaderKey.ENTITIES_EYES_TRANS : ShaderKey.ENTITIES_TRANSLUCENT;
        String name = key.getName();
        FogMode fogMode = fog ? FogMode.PER_VERTEX : FogMode.OFF;
        RibbonCompiler.begin(fullbright);
        try {
            ProgramSource source = resolver.resolveNullable(key.getProgram());
            ShaderSupplier compiled =
                    source != null
                            ? createShader(
                                    name,
                                    key,
                                    source,
                                    key.getProgram(),
                                    AlphaTests.OFF,
                                    TracerRibbon.FORMAT,
                                    fogMode,
                                    false,
                                    fullbright,
                                    false,
                                    false,
                                    false,
                                    Patch.VANILLA)
                            : ShaderCreator.createFallback(
                                    name,
                                    key,
                                    AlphaTests.OFF,
                                    TracerRibbon.FORMAT,
                                    RibbonCompiler.BLEND,
                                    (IrisRenderingPipeline) (Object) this,
                                    fogMode,
                                    false,
                                    false,
                                    false,
                                    false,
                                    fullbright);
            cached = compiled.shader().get();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        } finally {
            RibbonCompiler.end();
        }
        loadedShaders.add(cached);
        if (!fog) hbm$emissiveNoFogRibbon = cached;
        else if (fullbright) hbm$emissiveRibbon = cached;
        else hbm$litRibbon = cached;
        return cached;
    }

    @Override
    public ExtendedShader hbm$program(WorldRenderPipeline pipeline) {
        var world = (IrisRenderingPipeline) (Object) this;
        int phase = WorldShaderCompiler.phase(world, HandRenderer.getInstance());
        boolean nativeSky = pipeline.family == WorldRenderPipeline.Family.NATIVE_SKY;
        if (nativeSky
                && (phase != 0
                        || !world.isBeforeTranslucent
                        || !SKY_PHASES.contains(world.getPhase()))) {
            throw new UnsupportedOperationException(
                    "native sky requires the main Iris sky before translucents: phase="
                            + phase
                            + ", worldPhase="
                            + world.getPhase()
                            + ", before="
                            + world.isBeforeTranslucent);
        }
        int index = pipeline.index * 5 + phase;
        if (index >= hbm$programs.length) hbm$programs = Arrays.copyOf(hbm$programs, index + 160);
        ExtendedShader cached = hbm$programs[index];
        if (cached != null) return cached;
        cached = nativeSky ? hbm$native(pipeline, ShaderKey.SKY_BASIC) : hbm$pack(pipeline, phase);
        loadedShaders.add(cached);
        return hbm$programs[index] = cached;
    }

    @Unique
    private ExtendedShader hbm$pack(WorldRenderPipeline pipeline, int phase) {
        ShaderKey key = WorldShaderCompiler.key(pipeline, phase);
        ProgramSource source = resolver.resolveNullable(key.getProgram());
        String name = key.getName();
        if (phase != 4
                && pipeline.emission
                && pipeline.alphaAdditive
                && (pipeline.family == WorldRenderPipeline.Family.ENTITY
                        || pipeline.family == WorldRenderPipeline.Family.PARTICLE
                        || pipeline.family == WorldRenderPipeline.Family.LIGHTNING)) {
            ContractProgram contract =
                    pipeline.family == WorldRenderPipeline.Family.LIGHTNING
                            ? ContractProgram.GBUFFERS_NATIVE_ADDITIVE_COLOR
                            : ContractProgram.GBUFFERS_NATIVE_ADDITIVE;
            ProgramSource emission =
                    ((dev.engine_room.flywheel.iris.compile.ContractProgramSet) (hbm$programSet))
                            .flywheel$contractSource(contract);
            if (emission != null) {
                source = emission;
                name = hbm$contractName(contract);
            }
        }
        if (source == null)
            return hbm$native(
                    pipeline,
                    switch (phase) {
                        case 2 -> ShaderKey.HAND_CUTOUT;
                        case 3 -> ShaderKey.HAND_TRANSLUCENT;
                        case 4 -> ShaderKey.SHADOW_BASIC_COLOR;
                        default -> ShaderKey.BASIC_COLOR;
                    });
        AlphaTest alpha =
                pipeline.alphaCutout != 0
                        ? new AlphaTest(AlphaTestFunction.GEQUAL, pipeline.alphaCutout)
                        : pipeline.getShaderDefines().flags().contains("DISCARD_ZERO_ALPHA")
                                ? new AlphaTest(AlphaTestFunction.GREATER, 0)
                                : AlphaTests.OFF;
        WorldShaderCompiler.begin(pipeline, source, phase == 4);
        try {
            ShaderSupplier compiled =
                    phase == 4
                            ? createShadowShader(
                                    name,
                                    key,
                                    source,
                                    key.getProgram(),
                                    alpha,
                                    pipeline.getVertexFormatBinding(0),
                                    key.isIntensity(),
                                    pipeline.fullbright,
                                    key.isText(),
                                    false,
                                    Patch.VANILLA)
                            : createShader(
                                    name,
                                    key,
                                    source,
                                    key.getProgram(),
                                    alpha,
                                    pipeline.getVertexFormatBinding(0),
                                    pipeline.fog ? FogMode.PER_VERTEX : FogMode.OFF,
                                    key.isIntensity(),
                                    pipeline.fullbright,
                                    false,
                                    key.isText(),
                                    false,
                                    Patch.VANILLA);
            return compiled.shader().get();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        } finally {
            WorldShaderCompiler.end();
        }
    }

    @Unique
    private ExtendedShader hbm$native(WorldRenderPipeline pipeline, ShaderKey key) {
        var sources =
                NativeShaderSources.of(
                        pipeline.getLocation().getPath().replace('/', '_'), pipeline);
        VertexFormat format = pipeline.getVertexFormatBinding(0);
        return new ExtendedShader(
                (IrisRenderingPipeline) (Object) this,
                key.isShadow() ? NATIVE_SHADOW : NATIVE,
                Map.of(
                        PatchShaderType.VERTEX,
                        sources.vertex(),
                        PatchShaderType.FRAGMENT,
                        sources.fragment()),
                null,
                new int[] {0},
                null,
                AlphaTests.OFF,
                new ShaderAttributeInputs(format, pipeline.fullbright, false, false, false, false),
                format,
                key);
    }
}
