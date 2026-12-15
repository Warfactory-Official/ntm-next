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

package com.hbm.blocks.generic;

import com.hbm.NuclearTech;
import com.hbm.advancement.HbmCriteria;
import com.hbm.config.HbmConfig;
import com.hbm.config.RuntimeConfig;
import com.hbm.items.ModItems;
import com.hbm.sound.EntitySounds;
import com.hbm.sound.ModSounds;
import com.hbm.util.RegistryUtil;
import com.hbm.world.NtmWorldgenFields;
import com.hbm.world.WorldgenHash;
import com.hbm.world.gen.RedRoom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class KeyholeBlock extends Block {

    private static final long ROOM = WorldgenHash.identifier(RegistryUtil.id("red_room"));

    public KeyholeBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected ItemStack getCloneItemStack(
            LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return new ItemStack(Items.STONE);
    }

    @Override
    protected InteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit) {
        return unlock(stack, level, pos, player, hit.getDirection(), false);
    }

    static InteractionResult unlock(
            ItemStack stack,
            Level level,
            BlockPos pos,
            Player player,
            Direction side,
            boolean black) {
        boolean cracked = stack.is(ModItems.KEY_RED_CRACKED.get());
        if ((!cracked && !stack.is(ModItems.KEY_RED.get())) || side.getAxis().isVertical())
            return InteractionResult.PASS;
        if (cracked) stack.shrink(1);
        if (level instanceof ServerLevel server) {
            RedRoom.open(server, pos, side, black, NtmWorldgenFields.get(server).random(ROOM, pos));
            EntitySounds.play(
                    player,
                    player.getX(),
                    player.getY(),
                    player.getZ(),
                    ModSounds.LOCK_OPEN.get(),
                    SoundSource.BLOCKS,
                    1.0F,
                    1.0F);
            HbmCriteria.ROOM_OPENED.get().trigger((ServerPlayer) player);
            if (((RuntimeConfig) HbmConfig.RUNTIME).extendedLogging()) {
                NuclearTech.LOGGER.info(
                        "[{} ROOM] Opened {} room at {} / {} / {} by {}!",
                        black ? "BLACK" : "RED",
                        black ? "black" : "red",
                        pos.getX(),
                        pos.getY(),
                        pos.getZ(),
                        player.getDisplayName().getString());
            }
        }
        return InteractionResult.SUCCESS;
    }
}
