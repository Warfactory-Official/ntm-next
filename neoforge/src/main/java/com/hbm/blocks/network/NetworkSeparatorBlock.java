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

package com.hbm.blocks.network;

import com.hbm.blockentity.network.BlockEntityNetworkSeparator;
import com.hbm.blocks.ModBlockEntities;
import com.hbm.blocks.TickingEntityBlock;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.capability.CapabilityBlock;
import com.hbm.capability.MachineCaps;
import com.hbm.interfaces.LookOverlay;
import com.hbm.interfaces.LookOverlayProvider;
import com.hbm.inventory.BlockMenus;
import com.hbm.util.NumberFormatter;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class NetworkSeparatorBlock extends MultiblockCoreBlock
        implements TickingEntityBlock, CapabilityBlock, LookOverlayProvider {
    public NetworkSeparatorBlock(Properties properties) {
        super(properties);
    }

    @Override
    public int passiveCoreMask() {
        return MASK_EAST | MASK_WEST;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntityNetworkSeparator(pos, state);
    }

    @Override
    public MachineCaps caps() {
        return MachineCaps.of(ModBlockEntities.NETWORK_SEPARATOR).powerIn().powerOut();
    }

    @Override
    protected InteractionResult useAtCore(
            BlockState state, Level level, BlockPos core, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown()) return InteractionResult.PASS;
        if (!(level.getBlockEntity(core) instanceof BlockEntityNetworkSeparator separator))
            return InteractionResult.PASS;
        if (!level.isClientSide()) BlockMenus.open(player, separator);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void buildLookOverlay(Level level, BlockPos pos, LookOverlay info) {
        if (!(level.getBlockEntity(pos) instanceof BlockEntityNetworkSeparator separator)) return;
        info.title(getName(), 0xffff00, 0x404000)
                .row(
                        Component.literal("-> ")
                                .withStyle(ChatFormatting.GREEN)
                                .append(
                                        Component.translatable(
                                                        "hbm.overlay.networkSeparator.flowTick",
                                                        NumberFormatter.formatCompact(
                                                                separator.deltaTick[19]))
                                                .withStyle(ChatFormatting.WHITE))
                                .append(Component.literal(" ->").withStyle(ChatFormatting.RED)))
                .row(
                        Component.literal("-> ")
                                .withStyle(ChatFormatting.GREEN)
                                .append(
                                        Component.translatable(
                                                        "hbm.overlay.networkSeparator.flowSecond",
                                                        NumberFormatter.formatCompact(
                                                                separator.deltaSecond))
                                                .withStyle(ChatFormatting.WHITE))
                                .append(Component.literal(" ->").withStyle(ChatFormatting.RED)))
                .row(
                        Component.translatable(
                                "hbm.overlay.networkSeparator.configured",
                                NumberFormatter.formatCompact(separator.configuredLimit)))
                .row(
                        Component.translatable(
                                "hbm.overlay.networkSeparator.priority",
                                Component.literal(separator.priority.name())
                                        .withStyle(ChatFormatting.YELLOW)));
        if (separator.redstone) {
            info.row(
                    Component.translatable("hbm.overlay.networkSeparator.disabled")
                            .withStyle(ChatFormatting.RED));
        }
    }

    @java.lang.Override
    public boolean wantsNeighborUpdates() {
        return true;
    }

    @java.lang.Override
    public void cellNeighborChanged(
            net.minecraft.server.level.ServerLevel level,
            net.minecraft.core.BlockPos core,
            net.minecraft.core.BlockPos cell) {
        net.minecraft.world.level.block.entity.BlockEntity hbm$be = level.getBlockEntity(core);
        if (hbm$be instanceof BlockEntityNetworkSeparator)
            ((BlockEntityNetworkSeparator) hbm$be).refreshRedstone();
    }
}
