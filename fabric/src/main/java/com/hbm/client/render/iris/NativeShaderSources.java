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

package com.hbm.client.render.iris;

import com.hbm.client.render.WorldRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import dev.engine_room.flywheel.backend.compile.NativeShaderPreprocessor;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;

public record NativeShaderSources(String vertex, String fragment) {
    public static NativeShaderSources of(String name, WorldRenderPipeline pipeline) {
        var defines =
                pipeline.getShaderDefines()
                        .withOverrides(
                                ShaderDefines.builder()
                                        .define("gl_VertexIndex", "gl_VertexID")
                                        .build());
        return new NativeShaderSources(
                NativeShaderPreprocessor.preprocess(
                        source(
                                ((RenderPipeline) pipeline).getShaders().get(ShaderType.VERTEX),
                                ShaderType.VERTEX),
                        name + ".vsh",
                        ShaderType.VERTEX,
                        defines),
                NativeShaderPreprocessor.preprocess(
                        source(
                                ((RenderPipeline) pipeline).getShaders().get(ShaderType.FRAGMENT),
                                ShaderType.FRAGMENT),
                        name + ".fsh",
                        ShaderType.FRAGMENT,
                        defines));
    }

    private static String source(Identifier id, ShaderType type) {
        try {
            return Minecraft.getInstance()
                    .getResourceManager()
                    .getResourceOrThrow(type.idConverter().idToFile(id))
                    .readAllAsString();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
