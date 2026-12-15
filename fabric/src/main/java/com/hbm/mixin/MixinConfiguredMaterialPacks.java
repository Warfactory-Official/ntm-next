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

package com.hbm.mixin;

import com.google.common.collect.ImmutableMap;
import com.hbm.inventory.material.ConfiguredMaterialPack;
import com.hbm.inventory.material.ConfiguredMaterials;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PackRepository.class)
public abstract class MixinConfiguredMaterialPacks {
    @ModifyReturnValue(method = "discoverAvailable", at = @At("RETURN"))
    private Map<String, Pack> hbm$configuredResources(Map<String, Pack> available) {
        if (!ConfiguredMaterials.initialized()) return available;
        var packs = new LinkedHashMap<>(available);
        packs.put(
                ConfiguredMaterialPack.ID,
                ConfiguredMaterialPack.create((PackRepository) (Object) this));
        return ImmutableMap.copyOf(packs);
    }
}
