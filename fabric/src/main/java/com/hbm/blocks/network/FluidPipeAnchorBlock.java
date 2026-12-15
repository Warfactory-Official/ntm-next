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

import com.hbm.api.fluidmk2.FluidPipeGraph;
import com.hbm.api.fluidmk2.PipeData;
import com.hbm.api.ntl.PneumaticData;
import com.hbm.api.ntl.PneumaticNetwork;
import com.hbm.blockentity.network.PipeAnchorBlockEntity;
import com.hbm.blocks.TickingEntityBlock;
import com.hbm.interfaces.LookOverlay;
import com.hbm.inventory.fluid.NTMFluidProperties;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public class FluidPipeAnchorBlock extends FluidDuctBlock
        implements TickingEntityBlock, SimpleWaterloggedBlock {

    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;
    public static final double MAX_PIPE_LENGTH = 10;

    private static final VoxelShape[] SHAPES = buildShapes();

    public FluidPipeAnchorBlock(Properties properties) {
        this(properties, NetworkType.FLUID);
    }

    public FluidPipeAnchorBlock(Properties props, NetworkType networkType) {
        super(props);
        this.networkType = networkType;
        registerDefaultState(
                stateDefinition.any().setValue(FACING, Direction.UP).setValue(WATERLOGGED, false));
    }

    @Override
    public boolean hasFluidContact(
            Level level, BlockPos pos, BlockState state, Direction side, Fluid fluid) {
        return side == state.getValue(FACING).getOpposite()
                && switch (networkType) {
                    case FLUID -> super.hasFluidContact(level, pos, state, side, fluid);
                    case EXHAUST -> FluidPipeGraph.isSmoke(fluid);
                    case PNEUMATIC -> false;
                };
    }

    private static VoxelShape[] buildShapes() {
        VoxelShape[] shapes = new VoxelShape[6];
        double min = 4 / 16D, max = 12 / 16D;
        for (Direction facing : Direction.VALUES) {
            Direction dir = facing.getOpposite();
            shapes[facing.ordinal()] =
                    Shapes.box(
                            dir == Direction.WEST ? 0 : min,
                            dir == Direction.DOWN ? 0 : min,
                            dir == Direction.NORTH ? 0 : min,
                            dir == Direction.EAST ? 1 : max,
                            dir == Direction.UP ? 1 : max,
                            dir == Direction.SOUTH ? 1 : max);
        }
        return shapes;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, WATERLOGGED);
    }

    @Override
    protected VoxelShape getShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES[state.getValue(FACING).ordinal()];
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState()
                .setValue(FACING, ctx.getClickedFace())
                .setValue(
                        WATERLOGGED,
                        ctx.getLevel().getFluidState(ctx.getClickedPos()).is(Fluids.WATER));
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected int nodeMask(BlockState state) {
        return 1 << state.getValue(FACING).getOpposite().ordinal();
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PipeAnchorBlockEntity(pos, state);
    }

    @Override
    protected ItemStack getCloneItemStack(
            LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return new ItemStack(this);
    }

    public static class AnchorBlockItem extends BlockItem {

        public AnchorBlockItem(FluidPipeAnchorBlock block, Properties props) {
            super(block, props);
        }

        @Override
        public void appendHoverText(
                ItemStack stack,
                Item.TooltipContext context,
                TooltipDisplay display,
                Consumer<Component> adder,
                TooltipFlag flag) {
            String key = "desc.hbm.pipe_anchor";
            adder.accept(Component.translatable(key + ".line1"));
            adder.accept(Component.translatable(key + ".line2"));
        }
    }

    @Override
    protected BlockState updateShape(
            BlockState state,
            LevelReader level,
            ScheduledTickAccess ticks,
            BlockPos pos,
            Direction direction,
            BlockPos neighbourPos,
            BlockState neighbourState,
            RandomSource random) {
        if (state.getValue(WATERLOGGED))
            ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        return super.updateShape(
                state, level, ticks, pos, direction, neighbourPos, neighbourState, random);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED)
                ? Fluids.WATER.getSource(false)
                : super.getFluidState(state);
    }

    @Override
    public void buildLookOverlay(Level level, BlockPos pos, LookOverlay info) {
        info.title(getName());
        switch (networkType) {
            case FLUID -> addTypeLine(level, pos, info);
            case EXHAUST -> {
                for (Fluid smoke : FluidPipeGraph.smokes())
                    info.row(NTMFluidProperties.getDisplayName(smoke));
            }
            case PNEUMATIC -> {}
        }
    }

    public void attachNodes(ServerLevel level, BlockPos pos, BlockState state) {
        createNodes(level, pos, state);
    }

    @Override
    public boolean retypable() {
        return networkType == NetworkType.FLUID;
    }

    public final NetworkType networkType;

    public boolean canConnectPneumatic(BlockState state, Direction side) {
        return networkType == NetworkType.PNEUMATIC && side == state.getValue(FACING).getOpposite();
    }

    @Override
    protected void createNodes(ServerLevel level, BlockPos pos, BlockState state) {
        switch (networkType) {
            case FLUID -> super.createNodes(level, pos, state);
            case EXHAUST -> {
                for (Fluid smoke : FluidPipeGraph.smokes()) {
                    var graph = FluidPipeGraph.get(level, smoke);
                    if (graph.dataAt(pos.asLong()) == null)
                        graph.addNode(pos.asLong(), new PipeData(smoke), nodeMask(state));
                }
            }
            case PNEUMATIC -> {
                var graph = PneumaticNetwork.get(level);
                if (graph.dataAt(pos.asLong()) == null)
                    graph.addNode(pos.asLong(), PneumaticData.INSTANCE, nodeMask(state));
            }
        }
    }

    @Override
    protected void destroyNodes(ServerLevel level, BlockPos pos) {
        switch (networkType) {
            case FLUID -> super.destroyNodes(level, pos);
            case EXHAUST -> {
                for (Fluid smoke : FluidPipeGraph.smokes()) {
                    var graph = FluidPipeGraph.existing(level, smoke);
                    if (graph != null) graph.removeNode(pos.asLong());
                }
            }
            case PNEUMATIC -> PneumaticNetwork.removeNode(level, pos);
        }
    }

    public enum NetworkType {
        FLUID,
        EXHAUST,
        PNEUMATIC
    }
}
