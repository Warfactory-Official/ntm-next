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

import com.hbm.client.render.iris.experimental.ExperimentalPrograms;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.vertices.ImmediateState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RenderSystem.class)
public class MixinRenderSystem {
    @ModifyReturnValue(method = "getCompiledPipelineNullable", at = @At("RETURN"))
    private static CompiledRenderPipeline hbm$nativePrograms(
            CompiledRenderPipeline compiled, RenderPipeline pipeline) {
        if (!(compiled instanceof FrontendRenderPipeline original)
                || ImmediateState.bypass
                || ImmediateState.temporarilyIgnorePass
                || !(Iris.getPipelineManager().getPipelineNullable()
                        instanceof IrisRenderingPipeline world)
                || !world.shouldOverrideShaders()) return compiled;
        var shader = ExperimentalPrograms.of(world, pipeline);
        return shader == null ? compiled : shader.override(pipeline, original);
    }
}
