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

package com.hbm.fabric.mixin.bulk;

import com.hbm.world.bulk.BulkAction;
import com.hbm.world.bulk.BulkSnapshot;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(
        targets =
                "com.moulberry.axiom.packets.AxiomServerboundRequestChunkData$RequestChunkDataChunkProcessHandler",
        remap = false)
public abstract class MixinRequestChunkDataChunkProcessHandler {
    @Shadow @Final private BlockPos.MutableBlockPos mutableBlockPos;
    @Unique private @Nullable CompoundTag hbm$snapshot;

    @Shadow
    protected abstract void sendBlockEntity(ServerPlayer player, long now, BlockEntity blockEntity);

    @WrapOperation(
            method = "processChunk",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/block/state/BlockState;hasBlockEntity()Z"))
    private boolean hbm$capture(
            BlockState state,
            Operation<Boolean> original,
            @Local(argsOnly = true) ServerPlayer player,
            @Local(argsOnly = true) long now,
            @Local(argsOnly = true) ChunkPos chunkPos,
            @Local(argsOnly = true) LevelChunk chunk,
            @Local(name = "sectionY") int sectionY,
            @Local(name = "x") int x,
            @Local(name = "y") int y,
            @Local(name = "z") int z) {
        if (!BulkAction.owns(state)) return original.call(state);
        BlockPos pos =
                new BlockPos((chunkPos.x() << 4) + x, (sectionY << 4) + y, (chunkPos.z() << 4) + z);
        hbm$snapshot = BulkSnapshot.capture(chunk.getLevel(), pos);
        if (hbm$snapshot != null) {
            mutableBlockPos.set(pos);
            sendBlockEntity(player, now, null);
            hbm$snapshot = null;
        }
        return false;
    }

    @WrapOperation(
            method = "sendBlockEntity",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/block/entity/BlockEntity;saveWithoutMetadata(Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/nbt/CompoundTag;"))
    private CompoundTag hbm$replace(
            BlockEntity blockEntity,
            HolderLookup.Provider registries,
            Operation<CompoundTag> original) {
        return hbm$snapshot == null ? original.call(blockEntity, registries) : hbm$snapshot;
    }
}
