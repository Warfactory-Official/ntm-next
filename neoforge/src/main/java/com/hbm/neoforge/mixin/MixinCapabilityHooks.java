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

package com.hbm.neoforge.mixin;

import com.hbm.capability.CapabilityInvalidation.ChunkNotice;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.capabilities.CapabilityHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CapabilityHooks.class)
public abstract class MixinCapabilityHooks {
    @Unique
    private static final String CHUNK_NOTICE =
            "Lnet/minecraft/server/level/ServerLevel;invalidateCapabilities(Lnet/minecraft/world/level/ChunkPos;)V";

    @WrapOperation(
            method = "invalidateCapsOnChunkLoad",
            at = @At(value = "INVOKE", target = CHUNK_NOTICE))
    private static void hbm$chunkLoaded(ServerLevel level, ChunkPos pos, Operation<Void> original) {
        hbm$notice(level, pos, ChunkNotice.LOAD, original);
    }

    @WrapOperation(
            method = "invalidateCapsOnChunkUnload",
            at = @At(value = "INVOKE", target = CHUNK_NOTICE))
    private static void hbm$chunkUnloaded(
            ServerLevel level, ChunkPos pos, Operation<Void> original) {
        hbm$notice(level, pos, ChunkNotice.UNLOAD, original);
    }

    @Unique
    private static void hbm$notice(
            ServerLevel level, ChunkPos pos, ChunkNotice notice, Operation<Void> original) {
        ((com.hbm.interfaces.injected.ServerLevelExtension) (level)).hbm$chunkNotice(notice);
        try {
            original.call(level, pos);
        } finally {
            ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                    .hbm$chunkNotice(ChunkNotice.BROADCAST);
        }
    }
}
