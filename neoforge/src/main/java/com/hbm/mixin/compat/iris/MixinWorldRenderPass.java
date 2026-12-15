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

import com.hbm.client.render.iris.OwnedPrograms;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;
import net.irisshaders.iris.pipeline.IrisRenderPipeline;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderPass;
import net.irisshaders.iris.vertices.IrisVertexFormats;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = WorldRenderPass.class, remap = false)
public class MixinWorldRenderPass {
    @Shadow @Final private IrisRenderingPipeline iris;

    @WrapMethod(method = "overridePipeline")
    private FrontendRenderPipeline hbm$ownedPrograms(
            FrontendRenderPipeline pipeline, Operation<FrontendRenderPipeline> original) {
        var backend = pipeline.backendRenderPipeline();
        RenderPipeline source =
                backend instanceof IrisRenderPipeline override
                        ? override.source()
                        : ((net.irisshaders.iris.mixinterface.FrontendRenderPipelineAccess)
                                        (java.lang.Object) (pipeline))
                                .iris$getSource();
        var shader = source == null ? null : OwnedPrograms.of(iris, source);
        if (shader == null) return original.call(pipeline);
        if (backend instanceof IrisRenderPipeline override) {
            return shader == override.shader()
                    ? pipeline
                    : shader.override(source, pipeline, override.vertexFormats());
        }
        return shader.override(source, pipeline, IrisVertexFormats.getExtendedFormats(source));
    }
}
