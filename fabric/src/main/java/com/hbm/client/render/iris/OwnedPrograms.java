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

import com.hbm.client.render.WeaponRenderTypes;
import com.hbm.client.render.WorldRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.programs.ExtendedShader;
import org.jspecify.annotations.Nullable;

public interface OwnedPrograms {
    ExtendedShader hbm$ribbon(RenderPipeline pipeline);

    ExtendedShader hbm$program(WorldRenderPipeline pipeline);

    static @Nullable ExtendedShader of(IrisRenderingPipeline world, RenderPipeline source) {
        if (source == WeaponRenderTypes.TRACER_PIPELINE
                || source == WeaponRenderTypes.TRACER_FULLBRIGHT_PIPELINE
                || source == WeaponRenderTypes.TRACER_FULLBRIGHT_NO_FOG_PIPELINE) {
            return ((com.hbm.client.render.iris.OwnedPrograms) (world)).hbm$ribbon(source);
        }
        return source instanceof WorldRenderPipeline owned
                ? ((com.hbm.client.render.iris.OwnedPrograms) (world)).hbm$program(owned)
                : null;
    }
}
