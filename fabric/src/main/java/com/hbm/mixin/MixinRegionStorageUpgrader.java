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

import com.hbm.util.datafix.HbmDataFixers;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.worldupdate.RegionStorageUpgrader;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(RegionStorageUpgrader.class)
public abstract class MixinRegionStorageUpgrader {
    @Shadow @Final protected DataFixTypes dataFixType;

    @ModifyVariable(
            method = "tryProcessOnePosition",
            at = @At(value = "STORE", ordinal = 0),
            name = "changed")
    private boolean hbm$writeVersionedUpgrade(
            boolean changed, @Local(name = "chunkTag") CompoundTag chunkTag) {
        return changed
                || (dataFixType == DataFixTypes.CHUNK || dataFixType == DataFixTypes.ENTITY_CHUNK)
                        && !HbmDataFixers.chunkCurrent(chunkTag);
    }
}
