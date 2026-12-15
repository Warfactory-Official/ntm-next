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

package com.hbm.client.render.flywheel;

import dev.engine_room.flywheel.api.backend.BackendManager;
import dev.engine_room.flywheel.api.instance.GpuSimulation;
import dev.engine_room.flywheel.backend.BackendConfig;
import dev.engine_room.flywheel.backend.Backends;
import dev.engine_room.flywheel.backend.compile.IndirectPrograms;
import dev.engine_room.flywheel.backend.compile.ShaderCompilationMode;
import dev.engine_room.flywheel.backend.compile.ShaderWarmup;
import dev.engine_room.flywheel.backend.compile.VkPrograms;
import dev.engine_room.flywheel.backend.vk.VkCaps;
import dev.engine_room.flywheel.backend.vk.VkContext;
import dev.engine_room.flywheel.lib.util.ResourceUtil;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;

public final class GpuSimulationWarmup {
    private static final List<Identifier> SORT =
            List.of(
                    ResourceUtil.rl("internal/compute/sort_check.comp"),
                    ResourceUtil.rl("internal/compute/sort_small.comp"),
                    ResourceUtil.rl("internal/compute/sort_count.comp"),
                    ResourceUtil.rl("internal/compute/sort_prefix.comp"),
                    ResourceUtil.rl("internal/compute/sort_scatter.comp"));
    private static final Identifier PUBLISH =
            ResourceUtil.rl("internal/compute/publish_pages.comp");

    private GpuSimulationWarmup() {}

    public static void register(Supplier<List<GpuSimulation>> simulations) {
        Runnable warm = () -> warm(simulations.get());
        ShaderWarmup.register(warm);
        ShaderWarmup.registerGuest(warm);
    }

    private static void warm(List<GpuSimulation> simulations) {
        if (BackendConfig.INSTANCE.shaderCompilation() == ShaderCompilationMode.ON_DEMAND) return;
        if (VkContext.isVulkanHost()) {
            var programs = VkPrograms.get();
            if (programs == null || !simulates(programs)) return;
            for (var simulation : simulations) {
                for (var shader : shaders(simulation)) {
                    programs.gpuSimulationPipeline(
                            shader, simulation.doublePrecision(), simulation.defines());
                }
            }
            for (var shader : SORT) programs.gpuSortPipeline(shader);
            programs.gpuPublishPipeline(PUBLISH);
            return;
        }
        var programs = IndirectPrograms.get();
        if (programs == null || BackendManager.currentBackend() == Backends.INSTANCING) return;
        for (var simulation : simulations) {
            for (var shader : shaders(simulation))
                programs.getSimulationProgram(shader, simulation);
        }
        for (var shader : SORT) programs.getComputeProgram(shader);
        programs.getComputeProgram(PUBLISH);
    }

    private static boolean simulates(VkPrograms programs) {
        return programs.instanceRoute() != VkPrograms.InstanceRoute.DIRECT
                && VkCaps.SHADER_FLOAT64_NEGOTIATED
                && VkCaps.MAX_PER_STAGE_DESCRIPTOR_STORAGE_BUFFERS >= 8
                && VkCaps.canComputeWorkgroup(128, 1, 1);
    }

    private static List<Identifier> shaders(GpuSimulation simulation) {
        return List.of(
                simulation.initializeShader(), simulation.tickShader(), simulation.frameShader());
    }
}
