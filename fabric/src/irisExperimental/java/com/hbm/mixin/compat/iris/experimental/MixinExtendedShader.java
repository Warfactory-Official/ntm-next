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

package com.hbm.mixin.compat.iris.experimental;

import com.hbm.client.render.iris.RibbonCompiler;
import com.hbm.client.render.iris.RibbonShaderTransform;
import com.hbm.client.render.iris.WorldShaderCompiler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.irisshaders.iris.gl.blending.BlendMode;
import net.irisshaders.iris.pipeline.programs.ExtendedShader;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.shaderpack.preprocessor.JcppProcessor;
import net.irisshaders.iris.shaderpack.properties.ProgramDirectives;
import net.irisshaders.iris.targets.ColorAttachmentPlan;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ExtendedShader.class, remap = false)
public class MixinExtendedShader {
    @Unique private boolean hbm$resolvedBlend;

    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true)
    private static Map<PatchShaderType, String> hbm$ribbon(
            Map<PatchShaderType, String> sources,
            @Local(argsOnly = true) ProgramDirectives directives) {
        if (!RibbonCompiler.active()) return sources;
        var ribbon = new EnumMap<>(sources);
        ribbon.put(
                PatchShaderType.VERTEX,
                JcppProcessor.glslPreprocessSource(
                        RibbonShaderTransform.vertex(
                                sources.get(PatchShaderType.VERTEX), directives == null),
                        List.of()));
        ribbon.put(
                PatchShaderType.FRAGMENT,
                JcppProcessor.glslPreprocessSource(
                        RibbonShaderTransform.fragment(sources.get(PatchShaderType.FRAGMENT)),
                        List.of()));
        return ribbon;
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void hbm$resolvedBlend(CallbackInfo ci) {
        hbm$resolvedBlend = RibbonCompiler.active() || WorldShaderCompiler.active();
    }

    @WrapOperation(
            method =
                    "prepare(Lnet/irisshaders/iris/pipeline/programs/ExtendedShader$Variant;Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Ljava/util/List;Lnet/irisshaders/iris/targets/WorldRenderTargets$Phase;Lcom/mojang/renderpearl/api/GpuFormat;Z)Lnet/irisshaders/iris/backend/GraphicsPipeline;",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/irisshaders/iris/targets/ColorAttachmentPlan$Program;blends(Lnet/irisshaders/iris/shaderpack/properties/ProgramDirectives;Lnet/irisshaders/iris/gl/blending/BlendMode;)Ljava/util/List;"))
    private List<BlendMode> hbm$resolvedBlend(
            ColorAttachmentPlan.Program outputs,
            ProgramDirectives directives,
            BlendMode blend,
            Operation<List<BlendMode>> original) {
        if (!hbm$resolvedBlend) return original.call(outputs, directives, blend);
        int[] drawBuffers = directives.getDrawBuffers();
        var states = new ArrayList<BlendMode>(Collections.nCopies(drawBuffers.length, blend));
        for (var buffer : directives.getBufferBlendOverrides()) {
            for (int i = 0; i < drawBuffers.length; i++) {
                if (drawBuffers[i] == buffer.index()) states.set(i, buffer.blendMode());
            }
        }
        return outputs.remapBlends(states);
    }
}
