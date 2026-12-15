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

package com.hbm.entity.projectile;

import com.hbm.blocks.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class BulletClipContext extends ClipContext {

    private static final VoxelShape POST = Shapes.box(0.375, 0, 0.375, 0.625, 1, 0.625);

    public BulletClipContext(Vec3 from, Vec3 to, Entity source) {
        super(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source);
    }

    @Override
    public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
        VoxelShape shape = super.getBlockShape(state, level, pos);
        if (shape.isEmpty()) return shape;
        if (state.is(BlockTags.BARS)
                || state.is(ModBlocks.STEEL_GRATE.get())
                || state.is(ModBlocks.STEEL_GRATE_WIDE.get())) {
            return Shapes.empty();
        }
        if (state.getBlock() instanceof FenceBlock) {
            return state.is(ModBlocks.FENCE_METAL.get()) && straight(state) ? Shapes.empty() : POST;
        }
        return shape;
    }

    private static boolean straight(BlockState state) {
        boolean north = state.getValue(CrossCollisionBlock.NORTH),
                south = state.getValue(CrossCollisionBlock.SOUTH);
        boolean east = state.getValue(CrossCollisionBlock.EAST),
                west = state.getValue(CrossCollisionBlock.WEST);
        return north && south && !east && !west || east && west && !north && !south;
    }
}
