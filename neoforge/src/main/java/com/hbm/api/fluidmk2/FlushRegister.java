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

package com.hbm.api.fluidmk2;

import com.hbm.blockentity.TransitionWatch;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.capability.MachineCaps;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.uninos.graph.Distribution.IdentitySet;
import com.hbm.uninos.graph.EndpointRegistry;
import com.hbm.uninos.graph.LevelNodeGraph;
import com.hbm.util.TickPhase;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

public final class FlushRegister implements TransitionWatch.Watcher {

    private static final FlushLane[] NO_LANES = new FlushLane[0];
    private static final BlockPos[] NO_POSITIONS = new BlockPos[0];
    private static final Direction[] NO_SIDES = new Direction[0];
    private static final int[] NO_ENDS = new int[0];
    private static final long[] NO_WORDS = new long[0];

    private final FluidFlushSender machine;
    private final List<FluidHandler> gather = new ArrayList<>(4);
    private final IdentitySet<FluidHandler> seen = new IdentitySet<>();

    private FlushLane[] lanes = NO_LANES;
    private BlockPos[] positions = NO_POSITIONS;
    private long[] contactKeys = NO_WORDS;
    private Direction[] sides = NO_SIDES;
    private int[] laneEnd = NO_ENDS;
    private long[] probed = NO_WORDS;
    private long[] live = NO_WORDS;
    private long[] parked = NO_WORDS;
    private long[] buckets = NO_WORDS;

    private FluidHandler[] receivers = new FluidHandler[0];
    private Fluid[] receiverTypes = new Fluid[0];
    private BlockEntity[] owners = new BlockEntity[0];
    private BlockState[] ownerStates = new BlockState[0];
    private boolean derived;
    private boolean filed;
    private boolean inUse;

    public FlushRegister(FluidFlushSender machine) {
        this.machine = machine;
    }

    public void flush(ServerLevel level) {
        if (!derived) derive(level);
        if (positions.length == 0) return;
        long gameTime = level.getGameTime();
        BlockPos pos = machine.getBlockPos();
        boolean probed = false;
        int from = 0;
        for (int i = 0; i < lanes.length; i++) {
            int to = laneEnd[i];
            FlushLane lane = lanes[i];
            if (to > from
                    && TickPhase.every(gameTime, pos, lane.period())
                    && lane.enabled().getAsBoolean()) {
                FluidTankNTM tank = lane.tank();
                Fluid type = tank.getFluid();
                if (tank.getFill() > 0 && type != null && type != Fluids.EMPTY) {
                    if (!probed) {
                        probePending(level);
                        probed = true;
                    }
                    serve(level, lane, type, tank.getComponents(), tank.getPressure(), from, to);
                    if (!filed) return;
                }
            }
            from = to;
        }
    }

    public void invalidate() {
        derived = false;
    }

    void invalidateAt(long posKey) {
        if (posKey == machine.getBlockPos().asLong()) derived = false;
        for (int i = 0; i < contactKeys.length; i++) {
            if (contactKeys[i] != posKey
                    && (owners[i] == null || owners[i].getBlockPos().asLong() != posKey)) continue;
            clearReceiver(i);
            probed[i >>> 6] &= ~(1L << i);
            parked[i >>> 6] &= ~(1L << i);
        }
    }

    void invalidateChunk(long chunkKey) {
        if (LevelNodeGraph.chunkOf(machine.getBlockPos().asLong()) == chunkKey) derived = false;
        for (int i = 0; i < contactKeys.length; i++) {
            if (LevelNodeGraph.chunkOf(contactKeys[i]) != chunkKey
                    && (owners[i] == null
                            || LevelNodeGraph.chunkOf(owners[i].getBlockPos().asLong())
                                    != chunkKey)) continue;
            clearReceiver(i);
            probed[i >>> 6] &= ~(1L << i);
            parked[i >>> 6] &= ~(1L << i);
        }
    }

    void unpark() {
        Arrays.fill(parked, 0L);
    }

    long[] buckets() {
        return buckets;
    }

    void setBuckets(long[] keys) {
        buckets = keys;
    }

    void rememberBucket(long chunkKey) {
        for (long key : buckets) {
            if (key == chunkKey) return;
        }
        long[] grown = Arrays.copyOf(buckets, buckets.length + 1);
        grown[buckets.length] = chunkKey;
        buckets = grown;
    }

    private long machineChunk() {
        return LevelNodeGraph.chunkOf(machine.getBlockPos().asLong());
    }

    private void derive(ServerLevel level) {
        releaseReceivers();
        FlushLanes declaration = new FlushLanes(machine);
        machine.declareFlush(declaration);
        List<FlushLane> declared = declaration.lanes();

        BlockPos pos = machine.getBlockPos();
        List<BlockPos> contactPositions = new ArrayList<>();
        List<Direction> contactSides = new ArrayList<>();
        int[] ends = new int[declared.size()];
        for (int i = 0; i < declared.size(); i++) {
            declared.get(i)
                    .faces()
                    .collect(
                            level,
                            pos,
                            (contact, side) -> {
                                contactPositions.add(contact);
                                contactSides.add(side);
                            });
            ends[i] = contactPositions.size();
        }

        lanes = declared.toArray(NO_LANES);
        positions = contactPositions.toArray(NO_POSITIONS);
        sides = contactSides.toArray(NO_SIDES);
        laneEnd = ends;
        contactKeys = new long[positions.length];
        for (int i = 0; i < positions.length; i++) contactKeys[i] = positions[i].asLong();
        receivers = new FluidHandler[positions.length];
        receiverTypes = new Fluid[positions.length];
        owners = new BlockEntity[positions.length];
        ownerStates = new BlockState[positions.length];
        int words = (positions.length + 63) >>> 6;
        probed = new long[words];
        live = new long[words];
        parked = new long[words];
        derived = true;
        if (!filed) {
            filed = true;
            ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                    .hbm$transitions()
                    .watch(machine.getBlockPos().asLong(), this);
        }
        FlushIndex.of(level).rebind(this, chunkKeys());
    }

    @Override
    public void gone(BlockEntity be, boolean expired) {
        if (be == machine) {
            releaseReceivers();
            ServerLevel level = (ServerLevel) be.getLevel();
            ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                    .hbm$transitions()
                    .unwatch(be.getBlockPos().asLong(), this);
            FlushIndex.of(level).rebind(this, NO_WORDS);
            filed = false;
            derived = false;
            return;
        }
        for (int i = 0; i < owners.length; i++) {
            if (owners[i] != be) continue;
            clearReceiver(i);
            probed[i >>> 6] &= ~(1L << i);
        }
    }

    private long[] chunkKeys() {
        LongArrayList keys = new LongArrayList(4);
        keys.add(machineChunk());
        for (long contact : contactKeys) {
            long key = LevelNodeGraph.chunkOf(contact);
            if (!keys.contains(key)) keys.add(key);
        }
        return keys.toLongArray();
    }

    private void probePending(ServerLevel level) {
        int count = positions.length;
        for (int w = 0; w < probed.length; w++) {
            long todo = ~(probed[w] | parked[w]);
            while (todo != 0) {
                int i = (w << 6) + Long.numberOfTrailingZeros(todo);
                todo &= todo - 1;
                if (i >= count) return;
                probeContact(level, i);
            }
        }
    }

    private void probeContact(ServerLevel level, int i) {
        BlockPos at = positions[i];
        if (!LevelNodeGraph.resident(level, contactKeys[i])) {
            park(level, i, LevelNodeGraph.chunkOf(contactKeys[i]));
            return;
        }
        long blocker = MultiblockSurface.coreBlockingChunk(level, at);
        if (blocker != LevelNodeGraph.NO_BLOCKER) {
            park(level, i, blocker);
            return;
        }
        probed[i >>> 6] |= 1L << i;
        boolean present =
                FluidCaps.RECEIVER.getCapability(
                                (Level) level, at, null, null, FluidFace.any(sides[i]))
                        != null;
        if (present) live[i >>> 6] |= 1L << i;
        else live[i >>> 6] &= ~(1L << i);
    }

    private void park(ServerLevel level, int i, long chunkKey) {
        parked[i >>> 6] |= 1L << i;
        live[i >>> 6] &= ~(1L << i);
        FlushIndex.of(level).park(chunkKey, this);
    }

    private void clearReceiver(int index) {
        BlockEntity owner = owners[index];
        receivers[index] = null;
        receiverTypes[index] = null;
        owners[index] = null;
        ownerStates[index] = null;
        if (owner != null && !held(owner)) {
            ((com.hbm.interfaces.injected.ServerLevelExtension) (((ServerLevel) owner.getLevel())))
                    .hbm$transitions()
                    .unwatch(owner.getBlockPos().asLong(), this);
        }
    }

    private void releaseReceivers() {
        for (int i = 0; i < owners.length; i++) clearReceiver(i);
    }

    private boolean held(BlockEntity owner) {
        if (owner == machine) return true;
        for (BlockEntity other : owners) {
            if (other == owner) return true;
        }
        return false;
    }

    private FluidHandler receiver(ServerLevel level, int index, Fluid type) {
        BlockEntity owner = owners[index];
        if (receiverTypes[index] == type
                && owner != null
                && owner.getBlockState() == ownerStates[index]) return receivers[index];
        clearReceiver(index);
        BlockPos position = positions[index];
        FluidHandler receiver =
                FluidCaps.RECEIVER.getCapability(
                        (Level) level, position, null, null, FluidFace.of(sides[index], type));
        owner =
                receiver instanceof BlockEntity be
                        ? be
                        : EndpointRegistry.of(level)
                                .resolve(
                                        level,
                                        contactKeys[index],
                                        sides[index],
                                        MachineCaps.FLUID_IN);
        if (owner == null)
            owner =
                    MultiblockSurface.resolveOwner(
                            level, position, level.getBlockState(position), sides[index]);
        if (owner == null) return receiver;
        BlockPos at = owner.getBlockPos();
        long chunkKey = LevelNodeGraph.chunkOf(at.asLong());
        if (MultiblockCoreBlock.readableChunk(level, at.getX(), at.getZ()) == null) {
            probed[index >>> 6] &= ~(1L << index);
            park(level, index, chunkKey);
            return null;
        }
        if (!held(owner))
            ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                    .hbm$transitions()
                    .watch(at.asLong(), this);
        receivers[index] = receiver;
        receiverTypes[index] = type;
        owners[index] = owner;
        ownerStates[index] = owner.getBlockState();
        FlushIndex.of(level).park(chunkKey, this);
        return receiver;
    }

    private void serve(
            ServerLevel level,
            FlushLane lane,
            Fluid type,
            DataComponentPatch components,
            int pressure,
            int from,
            int to) {
        List<FluidHandler> out = inUse ? new ArrayList<>(4) : gather;
        boolean pooled = out == gather;
        IdentitySet<FluidHandler> identities = pooled ? seen : new IdentitySet<>();
        if (pooled) inUse = true;
        try {
            FluidHandler provider = lane.provider();
            for (int i = from; i < to; i++) {
                if ((live[i >>> 6] & (1L << i)) == 0) continue;
                FluidHandler receiver = receiver(level, i, type);
                if (receiver == null || receiver == provider) continue;
                if (identities.add(receiver)) out.add(receiver);
            }
            if (out.isEmpty()) return;
            FluidNetwork.provideDirect(provider, type, components, pressure, out);
        } finally {
            if (pooled) {
                gather.clear();
                seen.clear();
                inUse = false;
            }
        }
    }
}
