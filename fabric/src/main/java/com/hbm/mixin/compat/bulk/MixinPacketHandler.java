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

package com.hbm.mixin.compat.bulk;

import com.hbm.blocks.multiblock.MultiblockCoreBlock.PlacementTarget;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.world.bulk.BulkAction;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import nl.requios.effortlessbuilding.buildmode.BuildSettings;
import nl.requios.effortlessbuilding.compat.ae2.AE2Integration;
import nl.requios.effortlessbuilding.network.PacketHandler;
import nl.requios.effortlessbuilding.utilities.BlockEntry;
import nl.requios.effortlessbuilding.utilities.InventoryHelper;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(value = PacketHandler.class, remap = false)
public abstract class MixinPacketHandler {
    @WrapMethod(method = {"handlePlaceBuildMode", "handleBreakBuildMode"})
    private static void hbm$bulk(
            @Coerce Object packet, ServerPlayer player, Operation<Void> original) {
        try (var bulk = BulkAction.begin(player.isCreative())) {
            original.call(packet, player);
        }
    }

    @WrapOperation(
            method = "handleBreakBuildMode",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnl/requios/effortlessbuilding/utilities/InventoryHelper;giveOrDropItems(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/Item;I)V"))
    private static void hbm$returnStack(
            Player player,
            Item item,
            int count,
            Operation<Void> original,
            @Local(name = "drop") ItemStack drop,
            @Local(name = "oldState") BlockState state) {
        if (BulkAction.owns(state))
            player.getInventory().placeItemBackInInventory(drop.copy(), Prediction.SERVER_ONLY);
        else original.call(player, item, count);
    }

    @Shadow
    private static void transferBlockItemData(
            ServerLevel level, ServerPlayer player, BlockPos pos, ItemStack stack) {
        throw new AssertionError();
    }

    @WrapOperation(
            method = "handlePlaceBuildMode",
            slice =
                    @Slice(
                            to =
                                    @At(
                                            value = "INVOKE",
                                            ordinal = 1,
                                            target =
                                                    "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z")),
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnl/requios/effortlessbuilding/buildmode/BuildSettings;canPlaceAt(Lnet/minecraft/world/level/Level;"
                                            + "Lnet/minecraft/core/BlockPos;Lnl/requios/effortlessbuilding/buildmode/BuildSettings$ReplaceMode;"
                                            + "Lnet/minecraft/world/item/ItemStack;)Z"))
    private static boolean hbm$placementClear(
            Level level,
            BlockPos pos,
            BuildSettings.ReplaceMode mode,
            ItemStack offHand,
            Operation<Boolean> original,
            @Local(argsOnly = true) ServerPlayer player,
            @Local(name = "held") ItemStack held,
            @Local(name = "mapEntry") Map.Entry<BlockPos, BlockEntry> entry,
            @Share("destination") LocalRef<PlacementTarget> destination) {
        destination.set(null);
        if (!original.call(level, pos, mode, offHand)) return false;
        Item item = held.getItem() instanceof BlockItem ? held.getItem() : entry.getValue().item;
        var machine = hbm$machine(item);
        if (machine == null) return true;
        ItemStack stack = held.getItem() == item ? held : new ItemStack(item);
        var target = machine.playerPlacement(pos, null, player);
        if (!machine.placementClear(level, target, player, stack)) return false;
        destination.set(target);
        return true;
    }

    @ModifyExpressionValue(
            method = "handlePlaceBuildMode",
            at = {
                @At(
                        value = "INVOKE",
                        ordinal = 0,
                        target =
                                "Lnet/minecraft/world/level/block/state/BlockState;canBeReplaced()Z"),
                @At(
                        value = "INVOKE",
                        ordinal = 1,
                        target =
                                "Lnet/minecraft/world/level/block/state/BlockState;canBeReplaced()Z")
            })
    private static boolean hbm$skipAnchorDrops(
            boolean replaceable, @Share("destination") LocalRef<PlacementTarget> destination) {
        return replaceable || destination.get() != null;
    }

    @WrapOperation(
            method = "handlePlaceBuildMode",
            at = {
                @At(
                        value = "INVOKE",
                        ordinal = 0,
                        target =
                                "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"),
                @At(
                        value = "INVOKE",
                        ordinal = 1,
                        target =
                                "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z")
            })
    private static boolean hbm$placeCore(
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            int flags,
            Operation<Boolean> original,
            @Local(argsOnly = true) ServerPlayer player,
            @Local(name = "held") ItemStack held,
            @Local(name = "mapEntry") Map.Entry<BlockPos, BlockEntry> entry,
            @Share("destination") LocalRef<PlacementTarget> destination) {
        var target = destination.get();
        if (target != null) {
            var machine = (MultiblockCoreBlock) state.getBlock();
            BlockPos core = target.core();
            boolean placed =
                    original.call(level, core, machine.coreStateForPlacement(level, target), flags);
            if (placed && !(held.getItem() instanceof BlockItem)) {
                transferBlockItemData(level, player, core, new ItemStack(entry.getValue().item));
            }
            return placed;
        }
        boolean placed = original.call(level, pos, state, flags);
        if (placed && !(held.getItem() instanceof BlockItem) && BulkAction.owns(state))
            state.getBlock()
                    .setPlacedBy(level, pos, state, player, new ItemStack(entry.getValue().item));
        return placed;
    }

    @WrapOperation(
            method = "handlePlaceBuildMode",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnl/requios/effortlessbuilding/utilities/InventoryHelper;supplementFromNetwork("
                                            + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/Item;I)I"))
    private static int hbm$countNetworkStock(
            Player player, Item item, int needed, Operation<Integer> original) {
        if (hbm$machine(item) == null) return original.call(player, item, needed);
        return needed <= 0 ? 0 : Math.min(needed, AE2Integration.countOnNetwork(player, item));
    }

    @WrapOperation(
            method = "handlePlaceBuildMode",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnl/requios/effortlessbuilding/utilities/InventoryHelper;consumeItems("
                                            + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/Item;I)I"))
    private static int hbm$payForPlacedCores(
            Player player, Item item, int count, Operation<Integer> original) {
        int consumed = original.call(player, item, count);
        if (consumed < count && hbm$machine(item) != null) {
            consumed += InventoryHelper.supplementFromNetwork(player, item, count - consumed);
        }
        return consumed;
    }

    @Unique
    private static @Nullable MultiblockCoreBlock hbm$machine(Item item) {
        return item instanceof BlockItem blockItem
                        && blockItem.getBlock() instanceof MultiblockCoreBlock machine
                ? machine
                : null;
    }

    @ModifyArg(
            method = "handlePlaceBuildMode",
            index = 2,
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnl/requios/effortlessbuilding/network/PacketHandler;transferBlockItemData("
                                            + "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;"
                                            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V"))
    private static BlockPos hbm$transferCoreData(
            BlockPos pos, @Share("destination") LocalRef<PlacementTarget> destination) {
        var target = destination.get();
        return target == null ? pos : target.core();
    }

    @ModifyExpressionValue(
            method = "handlePlaceBuildMode",
            at = {
                @At(
                        value = "INVOKE",
                        ordinal = 0,
                        target =
                                "Lnet/minecraft/core/BlockPos;immutable()Lnet/minecraft/core/BlockPos;"),
                @At(
                        value = "INVOKE",
                        ordinal = 1,
                        target =
                                "Lnet/minecraft/core/BlockPos;immutable()Lnet/minecraft/core/BlockPos;")
            })
    private static BlockPos hbm$coreUndoPosition(
            BlockPos pos, @Share("destination") LocalRef<PlacementTarget> destination) {
        var target = destination.get();
        return target == null ? pos : target.core();
    }
}
