/*
 * SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
 * SPDX-FileCopyrightText: HbmMods (The Bobcat)
 * SPDX-License-Identifier: LGPL-3.0-only
 *
 * Copyright (C) 2026 movblock. All rights reserved.
 * Copyright (C) HbmMods (The Bobcat). All rights reserved.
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

package com.hbm.blocks.generic;

import com.hbm.blockentity.prop.PedestalBlockEntity;
import com.hbm.blocks.ModBlocks;
import com.hbm.itempool.ItemPool;
import com.hbm.itempool.ItemPoolIds;
import com.hbm.util.RegistryUtil;
import com.hbm.world.NtmWorldgenFields;
import com.hbm.world.WorldgenHash;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

public class RedBrickBlock extends Block {
    public static final int PLAIN = 6;
    public static final int SEAL = 7;
    public static final IntegerProperty FACE = IntegerProperty.create("face", 0, SEAL);

    private static final long SHAFT = WorldgenHash.identifier(RegistryUtil.id("red_room_shaft"));
    private static final int SHAFT_HALF = 4;
    private static final int SHAFT_HEIGHT = 15;
    private static final int SHAFT_DROP = 12;

    public RedBrickBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACE, 0));
    }

    public static boolean isShaftSeal(BlockState state) {
        return state.is(ModBlocks.BRICK_RED.get()) && state.getValue(FACE) == SEAL;
    }

    public static void buildShaft(ServerLevel level, BlockPos seal, Direction dir) {
        int x = seal.getX() + dir.getStepX() * SHAFT_HALF;
        int y = seal.getY() - SHAFT_DROP;
        int z = seal.getZ() + dir.getStepZ() * SHAFT_HALF;
        int top = y + SHAFT_HEIGHT - 1;
        int w = SHAFT_HALF;
        BlockState brick = ModBlocks.BRICK_RED.get().defaultBlockState().setValue(FACE, PLAIN);
        var cursor = new BlockPos.MutableBlockPos();

        for (int i = -w; i <= w; i++) {
            for (int layer : new int[] {y, top}) {
                set(level, cursor.set(x + i, layer, z + w), brick);
                set(level, cursor.set(x + i, layer, z - w), brick);
                set(level, cursor.set(x + w, layer, z + i), brick);
                set(level, cursor.set(x - w, layer, z + i), brick);
            }
        }

        Direction back = dir.getOpposite();
        for (int i = 1; i <= SHAFT_HEIGHT - 2; i++) {
            set(level, cursor.set(x + w, y + i, z + w), brick);
            set(level, cursor.set(x + w, y + i, z - w), brick);
            set(level, cursor.set(x - w, y + i, z + w), brick);
            set(level, cursor.set(x - w, y + i, z - w), brick);

            boolean open = i >= SHAFT_HEIGHT - 5;
            for (int j = -w + 1; j <= w - 1; j++) {
                if (!open || back != Direction.EAST)
                    set(level, cursor.set(x + w, y + i, z + j), brick);
                if (!open || back != Direction.WEST)
                    set(level, cursor.set(x - w, y + i, z + j), brick);
                if (!open || back != Direction.SOUTH)
                    set(level, cursor.set(x + j, y + i, z + w), brick);
                if (!open || back != Direction.NORTH)
                    set(level, cursor.set(x + j, y + i, z - w), brick);
            }
        }

        for (int i = -w + 1; i <= w - 1; i++) {
            for (int j = -w + 1; j <= w - 1; j++) {
                set(level, cursor.set(x + i, y, z + j), brick);
                set(level, cursor.set(x + i, top, z + j), brick);
                for (int k = 1; k <= SHAFT_HEIGHT - 2; k++) {
                    set(level, cursor.set(x + i, y + k, z + j), Blocks.AIR.defaultBlockState());
                }
            }
        }

        level.destroyBlock(seal.below(), false);
        level.destroyBlock(seal, false);

        BlockPos floor = new BlockPos(x, y + 1, z);
        BlockState pedestal =
                ModBlocks.PEDESTAL.get().defaultBlockState().setValue(PedestalBlock.SHAFT, true);
        level.setBlock(floor, pedestal, Block.UPDATE_ALL);
        var held = (PedestalBlockEntity) level.getBlockEntity(floor);
        held.hbm$syncSet$PedestalBlockEntity$display(
                ItemPool.getStack(
                        ItemPoolIds.TEMPORARY_GLUNCH_BEYOND_BLACK_ROOM_ITEM_POOL,
                        NtmWorldgenFields.get(level).random(SHAFT, seal)));
        held.setChanged();
        level.sendBlockUpdated(floor, pedestal, pedestal, Block.UPDATE_CLIENTS);
    }

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_ALL);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(
                        FACE, context.getNearestLookingDirection().getOpposite().get3DDataValue());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        int face = state.getValue(FACE);
        return face >= PLAIN
                ? state
                : state.setValue(
                        FACE, rotation.rotate(Direction.from3DDataValue(face)).get3DDataValue());
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        int face = state.getValue(FACE);
        return face >= PLAIN
                ? state
                : state.rotate(mirror.getRotation(Direction.from3DDataValue(face)));
    }
}
