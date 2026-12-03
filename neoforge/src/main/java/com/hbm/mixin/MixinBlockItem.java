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

import com.hbm.blocks.multiblock.MultiblockCoreBlock.PlacementTarget;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockItem.class)
public abstract class MixinBlockItem {
    @ModifyExpressionValue(
            method = "place",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/item/BlockItem;updatePlacementContext(Lnet/minecraft/world/item/context/BlockPlaceContext;)"
                                            + "Lnet/minecraft/world/item/context/BlockPlaceContext;"))
    private @Nullable BlockPlaceContext hbm$resolveCore(
            @Nullable BlockPlaceContext context,
            @Share("anchor") LocalRef<BlockPlaceContext> anchor,
            @Share("target") LocalRef<PlacementTarget> destination) {
        if (context == null
                || !(((BlockItem) (Object) this).getBlock() instanceof MultiblockCoreBlock machine))
            return context;
        var player = context.getPlayer();
        if (player == null) return null;
        var target =
                machine.playerPlacement(context.getClickedPos(), context.getClickedFace(), player);
        if (!machine.placementClear(context.getLevel(), target, player, context.getItemInHand()))
            return null;

        anchor.set(context);
        destination.set(target);
        return MultiblockCoreBlock.atCore(context, target.core());
    }

    @WrapOperation(
            method = "place",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/item/BlockItem;getPlacementState(Lnet/minecraft/world/item/context/BlockPlaceContext;)"
                                            + "Lnet/minecraft/world/level/block/state/BlockState;"))
    private @Nullable BlockState hbm$checkAnchor(
            BlockItem item,
            BlockPlaceContext context,
            Operation<BlockState> original,
            @Share("anchor") LocalRef<BlockPlaceContext> anchor,
            @Share("target") LocalRef<PlacementTarget> destination) {
        BlockPlaceContext check = anchor.get();
        if (check == null) return original.call(item, context);
        if (original.call(item, check) == null) return null;
        return ((MultiblockCoreBlock) item.getBlock())
                .coreStateForPlacement(context.getLevel(), destination.get());
    }

    @WrapOperation(
            method = "place",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/item/BlockItem;updateBlockStateFromTag(Lnet/minecraft/core/BlockPos;"
                                            + "Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;"
                                            + "Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState hbm$keepResolvedCore(
            BlockItem item,
            BlockPos pos,
            Level level,
            ItemStack stack,
            BlockState state,
            Operation<BlockState> original,
            @Share("target") LocalRef<PlacementTarget> destination) {
        if (destination.get() != null) return state;
        return original.call(item, pos, level, stack, state);
    }
}
