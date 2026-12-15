/*
 * SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
 * SPDX-FileCopyrightText: Contributors to Hbm's Nuclear Tech Mod
 * SPDX-License-Identifier: LGPL-3.0-only
 *
 * Copyright (C) 2026 movblock. All rights reserved.
 * Copyright (C) Contributors to Hbm's Nuclear Tech Mod. All rights reserved.
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS FILE HEADER.
 *
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License version 3 only,
 * as published by the Free Software Foundation.
 * This code is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public
 * License for more details.
 * 
 * You should have received a copy of the GNU Lesser General Public License
 * along with this code. If not, see <https://www.gnu.org/licenses/>.
 *
 * Under GPLv3 §7(c) and §7(e), these additional terms apply to LGPL-covered
 * material authored by movblock:
 *
 * - the license grants no rights to the name "NTM NEXT";
 * - a modified version must not be named NTM NEXT or presented as the
 *   official release, and must be marked as different from it.
 *
 * Accurately identifying a work as derived from NTM NEXT does not violate
 * these additional terms, provided it is clearly distinguished from the
 * official release and does not imply endorsement. Ports are encouraged to
 * acknowledge NTM NEXT as their upstream project and provide a link to it.
 */

package com.hbm.items.tool;

import com.hbm.api.redstoneoverradio.RadioCommandParser;
import com.hbm.handler.radio.RadioSystem;
import com.hbm.inventory.container.HeldItemMenu;
import com.hbm.inventory.container.ModMenus;
import com.hbm.items.ModDataComponents;
import com.hbm.util.ChunkUtil;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class ItemRTTYDesignator extends Item {

    public ItemRTTYDesignator(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player.isSpectator() || hand != InteractionHand.MAIN_HAND)
            return InteractionResult.PASS;
        if (player.isShiftKeyDown()) {
            HeldItemMenu.open(
                    player,
                    hand,
                    ModMenus.RTTY_DESIGNATOR,
                    Component.translatable("container.rttyDesignator"));
            return InteractionResult.SUCCESS;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.has(ModDataComponents.RTTY_PAGER_CHANNEL.get())) return InteractionResult.PASS;
        if (!level.isClientSide()) {
            LoadedView view = new LoadedView(level);
            Vec3 from = player.getEyePosition();
            Vec3 to = from.add(player.getViewVector(1.0F).scale(300.0D));
            BlockHitResult hit =
                    view.clip(
                            new ClipContext(
                                    from,
                                    to,
                                    ClipContext.Block.OUTLINE,
                                    ClipContext.Fluid.NONE,
                                    player));
            if (view.unloaded) return InteractionResult.PASS;
            BlockPos pos = hit.getBlockPos().relative(hit.getDirection());
            String coordinates =
                    pos.getX()
                            + RadioCommandParser.PARAM_SEP
                            + pos.getY()
                            + RadioCommandParser.PARAM_SEP
                            + pos.getZ();
            RadioSystem.send(level, RTTYPagerItem.channel(stack), coordinates);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> adder,
            TooltipFlag flag) {
        String channel = RTTYPagerItem.channel(stack);
        if (channel.isEmpty()) {
            adder.accept(
                    Component.translatable("desc.item.rttyPager.noChannelSet")
                            .withStyle(ChatFormatting.RED));
        } else {
            adder.accept(
                    Component.translatable("desc.item.rttyPager.channel", channel)
                            .withStyle(ChatFormatting.YELLOW));
        }
    }

    private static final class LoadedView implements BlockGetter {
        private final Level level;
        private boolean unloaded;

        private LoadedView(Level level) {
            this.level = level;
        }

        @Override
        public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
            return ChunkUtil.blockEntityIfLoaded(level, pos);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            BlockState state = ChunkUtil.blockStateIfLoaded(level, pos);
            if (state != null) return state;
            unloaded = true;
            return Blocks.AIR.defaultBlockState();
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return level.getHeight();
        }

        @Override
        public int getMinY() {
            return level.getMinY();
        }
    }
}
