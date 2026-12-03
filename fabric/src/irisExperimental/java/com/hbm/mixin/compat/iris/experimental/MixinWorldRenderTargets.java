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

import java.util.List;
import java.util.Map;
import net.irisshaders.iris.targets.ColorAttachmentPlan;
import net.irisshaders.iris.targets.WorldRenderTargets;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = WorldRenderTargets.class, remap = false)
public class MixinWorldRenderTargets {
    @Shadow @Final private Map<WorldRenderTargets.Phase, List<ColorAttachmentPlan>> plans;

    @Inject(method = "register", at = @At("HEAD"), cancellable = true)
    private void hbm$placed(
            String name,
            int[] drawBuffers,
            List<WorldRenderTargets.Phase> phases,
            CallbackInfo ci) {
        for (WorldRenderTargets.Phase phase : phases) {
            var sealed = plans.get(phase);
            if (sealed == null
                    || sealed.stream().noneMatch(plan -> plan.programNames().contains(name)))
                return;
        }
        ci.cancel();
    }
}
