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

import com.hbm.blockentity.network.RadioCounterBlockEntity;
import com.hbm.blockentity.network.RadioReaderBlockEntity;
import com.hbm.blockentity.network.RadioTorchBlockEntity;
import com.hbm.blockentity.network.RadioTorchControllerBlockEntity;
import com.hbm.blockentity.network.RadioTorchRelayBlockEntity;
import com.hbm.blocks.TickingEntityBlock;
import com.hbm.capability.NtmContracts;
import com.hbm.interfaces.LookOverlay;
import com.hbm.interfaces.LookOverlayProvider;
import com.hbm.inventory.BlockMenus;
import com.hbm.util.InventoryUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class RadioTorchBlock extends Block
        implements TickingEntityBlock, LookOverlayProvider {

    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private final Kind kind;

    public RadioTorchBlock(BlockBehaviour.Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(
                stateDefinition.any().setValue(FACING, Direction.UP).setValue(LIT, false));
    }

    private boolean canAttach(Level level, BlockPos support, Direction face) {
        BlockState state = level.getBlockState(support);
        return switch (kind) {
            case READER -> NtmContracts.ROR_VALUE_PROVIDER.at(level, support, state) != null;
            case CONTROLLER -> NtmContracts.ROR_INTERACTIVE.at(level, support, state) != null;
            case COUNTER ->
                    state.isFaceSturdy(level, support, face)
                            || InventoryUtil.containerAt(level, support) != null;
            case RELAY -> state.isFaceSturdy(level, support, face);
            default ->
                    state.isFaceSturdy(level, support, face)
                            || state.hasAnalogOutputSignal()
                            || state.isSignalSource();
        };
    }

    public Kind kind() {
        return kind;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction direction = context.getClickedFace();
        BlockPos support = context.getClickedPos().relative(direction.getOpposite());
        return canAttach(context.getLevel(), support, direction)
                ? defaultBlockState().setValue(FACING, direction)
                : null;
    }

    @Override
    protected void neighborChanged(
            BlockState state,
            Level level,
            BlockPos pos,
            Block source,
            @Nullable Orientation orientation,
            boolean moving) {
        super.neighborChanged(state, level, pos, source, orientation, moving);
        Direction facing = state.getValue(FACING);
        if (!canAttach(level, pos.relative(facing.getOpposite()), facing)) {
            if (!level.isClientSide()) level.destroyBlock(pos, true);
        } else if (level.getBlockEntity(pos) instanceof RadioTorchBlockEntity torch)
            torch.refreshAttached();
    }

    @Override
    protected VoxelShape getShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Direction direction = state.getValue(FACING);
        double min = 6D;
        double max = 10D;
        return switch (direction) {
            case DOWN -> Block.box(min, min, min, max, 16D, max);
            case UP -> Block.box(min, 0D, min, max, max, max);
            case NORTH -> Block.box(min, min, min, max, max, 16D);
            case SOUTH -> Block.box(min, min, 0D, max, max, max);
            case WEST -> Block.box(min, min, min, 16D, max, max);
            case EAST -> Block.box(0D, min, min, max, max, max);
        };
    }

    @Override
    protected VoxelShape getCollisionShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return RadioTorchBlockEntity.create(kind, pos, state);
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return kind == Kind.RECEIVER || kind == Kind.LOGIC;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        if (!isSignalSource(state)) return 0;
        return level.getBlockEntity(pos) instanceof RadioTorchBlockEntity radio
                ? radio.lastState
                : 0;
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown()) return InteractionResult.PASS;
        if (!level.isClientSide()
                && level.getBlockEntity(pos) instanceof RadioTorchBlockEntity radio) {
            BlockMenus.open(player, radio);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void buildLookOverlay(Level level, BlockPos pos, LookOverlay info) {
        if (!(level.getBlockEntity(pos) instanceof RadioTorchBlockEntity radio)) return;
        info.soloTitle(getName(), 0xffff00, 0x404000);
        switch (radio) {
            case RadioCounterBlockEntity counter -> {
                for (int i = 0; i < RadioCounterBlockEntity.FILTER_COUNT; i++) {
                    if (counter.channels[i].isEmpty()) continue;
                    info.row(
                            Component.translatable(
                                            "overlay.hbm.radio.freq_numbered",
                                            i + 1,
                                            counter.channels[i])
                                    .withStyle(ChatFormatting.AQUA));
                    info.row(
                            Component.translatable(
                                            "overlay.hbm.radio.signal_numbered",
                                            i + 1,
                                            counter.lastCounts[i])
                                    .withStyle(ChatFormatting.RED));
                }
            }
            case RadioReaderBlockEntity reader -> {
                for (int i = 0; i < reader.channels.length; i++) {
                    if (reader.channels[i].isEmpty() || reader.names[i].isEmpty()) continue;
                    info.row(
                            Component.literal(reader.channels[i] + ": " + reader.names[i])
                                    .withStyle(ChatFormatting.AQUA));
                }
            }
            case RadioTorchControllerBlockEntity controller ->
                    info.row(
                            Component.translatable("overlay.hbm.radio.freq", controller.channel)
                                    .withStyle(ChatFormatting.AQUA));
            case RadioTorchRelayBlockEntity relay -> {
                if (!relay.channel.isEmpty()) {
                    info.row(
                            Component.translatable("overlay.hbm.radio.freq", relay.channel)
                                    .withStyle(ChatFormatting.AQUA));
                }
                info.row(
                        Component.translatable("overlay.hbm.radio.signal", relay.result)
                                .withStyle(ChatFormatting.RED));
            }
            default -> {
                if (!radio.channel.isEmpty()) {
                    info.row(
                            Component.translatable("overlay.hbm.radio.freq", radio.channel)
                                    .withStyle(ChatFormatting.AQUA));
                }
                info.row(
                        Component.translatable("overlay.hbm.radio.signal", radio.lastState)
                                .withStyle(ChatFormatting.RED));
            }
        }
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    public enum Kind {
        SENDER,
        RECEIVER,
        COUNTER,
        LOGIC,
        READER,
        CONTROLLER,
        RELAY
    }

    @Override
    protected void onPlace(
            BlockState state,
            Level level,
            BlockPos pos,
            BlockState oldState,
            boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!(level.getBlockEntity(pos) instanceof RadioTorchBlockEntity torch)) return;
        torch.refreshAttached();
        if ((kind == Kind.RECEIVER || kind == Kind.LOGIC) && !oldState.is(this)) {
            torch.lastUpdate = level.getGameTime();
        }
    }
}
