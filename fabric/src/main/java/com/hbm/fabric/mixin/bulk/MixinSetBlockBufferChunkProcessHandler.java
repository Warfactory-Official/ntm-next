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
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.moulberry.axiom.world_modification.CompressedBlockEntity;
import it.unimi.dsi.fastutil.shorts.Short2ObjectMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(
        targets =
                "com.moulberry.axiom.packets.AxiomServerboundSetBuffer$SetBlockBufferChunkProcessHandler",
        remap = false)
public abstract class MixinSetBlockBufferChunkProcessHandler {
    @Shadow @Final
    private CompressedBlockEntity.@Nullable DecompressionLimiter decompressionLimiter;

    @Shadow private boolean blockEntityDecompressionFailed;

    @WrapOperation(
            method = "processChunk",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/chunk/LevelChunkSection;setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState hbm$record(
            LevelChunkSection section,
            int x,
            int y,
            int z,
            BlockState state,
            boolean checked,
            Operation<BlockState> original,
            @Local(name = "world") ServerLevel level,
            @Local(name = "blockEntityChunkMap")
                    @Nullable Short2ObjectMap<CompressedBlockEntity> blockEntities,
            @Local(name = "bx") int bx,
            @Local(name = "by") int by,
            @Local(name = "bz") int bz) {
        BlockPos pos = new BlockPos(bx, by, bz);
        BulkAction.record(level, pos, section.getBlockState(x, y, z), state);
        BlockState previous = original.call(section, x, y, z, state, checked);
        var data = blockEntities == null ? null : blockEntities.get((short) (x | y << 4 | z << 8));
        if (data == null || !BulkAction.relevant(state)) return previous;
        CompoundTag tag;
        try {
            tag = data.decompress(decompressionLimiter);
        } catch (RuntimeException _) {
            blockEntityDecompressionFailed = true;
            return previous;
        }
        BulkAction.imported(level, pos, tag);
        return previous;
    }
}
