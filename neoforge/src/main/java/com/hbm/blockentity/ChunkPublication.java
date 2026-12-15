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

package com.hbm.blockentity;

import com.hbm.api.fluidmk2.FluidHandler;
import com.hbm.api.fluidmk2.FluidPassthrough;
import com.hbm.api.fluidmk2.FlushIndex;
import com.hbm.blocks.multiblock.AssembledMembers;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.blocks.network.FluidPipeBlock;
import com.hbm.handler.UnstableFuses;
import com.hbm.uninos.graph.LevelNodeGraph;
import com.hbm.uninos.graph.PhysicalGraph;
import com.hbm.world.bulk.BulkAction;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.SignalGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;

public final class ChunkPublication {

    private ChunkPublication() {}

    public static void enter(ServerLevel level, LevelChunk chunk) {
        ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                .hbm$loadingChunks()
                .add(new Loading(chunk));
        level.getChunkSource().clearCache();
    }

    public static void abandon(LevelChunk chunk) {
        List<Loading> loading =
                ((com.hbm.interfaces.injected.ServerLevelExtension)
                                (((ServerLevel) chunk.getLevel())))
                        .hbm$loadingChunks();
        Loading entry = entry(loading, chunk);
        if (entry != null) loading.remove(entry);
    }

    public static void registered(ServerLevel level, LevelChunk chunk) {
        List<Loading> loading =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level)).hbm$loadingChunks();
        Loading entry = entry(loading, chunk);
        if (entry == null) return;
        entry.registering = false;
        try {
            for (BlockEntity be : List.copyOf(chunk.getBlockEntities().values())) {
                if (!be.isRemoved()) graphLoad(level, be);
            }
            long key = chunk.getPos().pack();
            ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                    .hbm$publishedChunks()
                    .add(key);
            promoteNow(level, chunk);
            if (!chunk.getFullStatus().isOrAfter(FullChunkStatus.FULL)) {
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                        .hbm$publishedChunks()
                        .remove(key);
                StructureAssemblyBlockEntity.chunkReadabilityChanged(level, key, false);
                suspend(level, chunk);
            }
        } finally {
            loading.remove(entry);
        }
    }

    public static @Nullable LevelChunk loading(ServerLevel level, int x, int z) {
        List<Loading> loading =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level)).hbm$loadingChunks();
        for (int i = loading.size() - 1; i >= 0; i--) {
            LevelChunk chunk = loading.get(i).chunk;
            ChunkPos pos = chunk.getPos();
            if (pos.x() == x && pos.z() == z) return chunk;
        }
        return null;
    }

    public static @Nullable LevelChunk loading(ChunkHolder holder) {
        ChunkAccess latest = holder.getLatestChunk();
        LevelChunk chunk =
                latest instanceof ImposterProtoChunk imposter
                        ? imposter.getWrapped()
                        : latest instanceof LevelChunk full ? full : null;
        return chunk != null
                        && entry(
                                        ((com.hbm.interfaces.injected.ServerLevelExtension)
                                                        (((ServerLevel) chunk.getLevel())))
                                                .hbm$loadingChunks(),
                                        chunk)
                                != null
                ? chunk
                : null;
    }

    public static boolean publishing(ServerLevel level, BlockPos pos) {
        Loading entry = entry(level, pos);
        return entry != null && !entry.registering;
    }

    public static void added(ServerLevel level, BlockEntity be) {
        if (BulkAction.deferPublication(level, be)) {
            ((com.hbm.interfaces.injected.ForeignBridgeHost) (be)).hbm$sever();
            return;
        }
        ((com.hbm.interfaces.injected.ForeignBridgeHost) (be)).hbm$rearm();
        UnstableFuses.onBlockLoad(level, be);
        if (be instanceof GraphResident) GraphResident.attach(level, be);
        if (be instanceof FluidHandler handler) {
            handler.forEachTank(tank -> tank.bindOwner(be));
            FluidPipeBlock.scheduleConnections(be);
        }
        Loading entry = entry(level, be.getBlockPos());
        if (entry == null || !entry.registering) graphLoad(level, be);
    }

    private static void graphLoad(ServerLevel level, BlockEntity be) {
        if (be instanceof StructureAssemblyBlockEntity seed) seed.initializeAssembly();
        if (be instanceof GraphResident resident) resident.onGraphLoad(level);
        be.getBlockState().getBlock().hbm$blockEntityLoaded(level, be);
        if (be instanceof GraphResident) PhysicalGraph.refreshAround(level, be.getBlockPos());
    }

    public static void risen(LevelChunk chunk) {
        ((com.hbm.interfaces.injected.ServerLevelExtension) (((ServerLevel) chunk.getLevel())))
                .hbm$risenChunks()
                .add(chunk);
    }

    public static void settle(ServerLevel level) {
        List<LevelChunk> pending =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level)).hbm$risenChunks();
        if (pending.isEmpty()) return;
        LevelChunk[] risen = pending.toArray(LevelChunk[]::new);
        pending.clear();
        level.getChunkSource().clearCache();
        for (LevelChunk chunk : risen) {
            if (chunk.getFullStatus().isOrAfter(FullChunkStatus.FULL)) promote(level, chunk);
        }
    }

    public static void promote(ServerLevel level, LevelChunk chunk) {
        if (!((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                .hbm$publishedChunks()
                .add(chunk.getPos().pack())) return;
        for (BlockEntity be : List.copyOf(chunk.getBlockEntities().values())) {
            if (be.isRemoved()) continue;
            ((com.hbm.interfaces.injected.ForeignBridgeHost) (be)).hbm$rearm();
            if (be.getBlockState().getBlock() instanceof MultiblockCoreBlock core) {
                core.invalidateCellCaps(
                        level,
                        be.getBlockPos(),
                        MultiblockCoreBlock.coreFacing(be.getBlockState()));
            }
        }
        ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                .hbm$transitions()
                .resumed(chunk.getPos().pack());
        promoteNow(level, chunk);
    }

    public static void ticketChanged(ServerLevel level, long pos, @Nullable ChunkHolder holder) {
        boolean published =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                        .hbm$publishedChunks()
                        .contains(pos);
        if (holder == null || !holder.getFullStatus().isOrAfter(FullChunkStatus.FULL)) {
            if (published) demote(level, ChunkPos.unpack(pos));
        } else if (!published
                && holder.getChunkIfPresentUnchecked(ChunkStatus.FULL)
                        instanceof LevelChunk chunk) {
            risen(chunk);
        }
    }

    public static void demote(ServerLevel level, ChunkPos pos) {
        boolean published =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                        .hbm$publishedChunks()
                        .remove(pos.pack());
        StructureAssemblyBlockEntity.chunkReadabilityChanged(level, pos.pack(), false);
        if (!published) return;
        ChunkAccess latest =
                level.getChunkSource()
                        .chunkMap
                        .getUpdatingChunkIfPresent(pos.pack())
                        .getLatestChunk();
        suspend(
                level,
                latest instanceof ImposterProtoChunk imposter
                        ? imposter.getWrapped()
                        : (LevelChunk) latest);
    }

    private static void suspend(ServerLevel level, LevelChunk chunk) {
        TransitionWatch watch =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level)).hbm$transitions();
        for (BlockEntity be : chunk.getBlockEntities().values()) {
            ((com.hbm.interfaces.injected.ForeignBridgeHost) (be)).hbm$sever();
            watch.gone(be, false);
        }
        watch.suspended(chunk.getPos().pack());
    }

    private static void promoteNow(ServerLevel level, LevelChunk chunk) {
        LongOpenHashSet members = AssembledMembers.declareIn(level, chunk);
        LevelNodeGraph.onChunkFull(level, chunk);
        FlushIndex.onChunkFull(level, chunk);
        FluidPassthrough.onChunkFull(level, chunk);
        if (members != null) AssembledMembers.check(level, members);
        StructureAssemblyBlockEntity.chunkReadabilityChanged(level, chunk.getPos().pack(), true);
    }

    private static @Nullable Loading entry(List<Loading> loading, LevelChunk chunk) {
        for (int i = loading.size() - 1; i >= 0; i--) {
            if (loading.get(i).chunk == chunk) return loading.get(i);
        }
        return null;
    }

    private static @Nullable Loading entry(ServerLevel level, BlockPos pos) {
        List<Loading> loading =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level)).hbm$loadingChunks();
        if (loading.isEmpty()) return null;
        int x = SectionPos.blockToSectionCoord(pos.getX());
        int z = SectionPos.blockToSectionCoord(pos.getZ());
        for (int i = loading.size() - 1; i >= 0; i--) {
            Loading entry = loading.get(i);
            ChunkPos at = entry.chunk.getPos();
            if (at.x() == x && at.z() == z) return entry;
        }
        return null;
    }

    public static SignalGetter signals(ServerLevel level, BlockPos origin) {
        LevelChunk publishing = loading(level, origin.getX() >> 4, origin.getZ() >> 4);
        if (publishing != null) return new Signals(level, publishing);
        ChunkHolder holder =
                level.getChunkSource().chunkMap.getUpdatingChunkIfPresent(ChunkPos.pack(origin));
        return new Signals(level, holder.getLatestChunk());
    }

    public static final class Loading {
        final LevelChunk chunk;
        boolean registering = true;

        Loading(LevelChunk chunk) {
            this.chunk = chunk;
        }
    }

    private record Signals(ServerLevel level, ChunkAccess owner) implements SignalGetter {
        private @Nullable ChunkAccess chunk(BlockPos pos) {
            int x = pos.getX() >> 4, z = pos.getZ() >> 4;
            if (owner.getPos().x() == x && owner.getPos().z() == z) return owner;
            ChunkHolder holder =
                    level.getChunkSource().chunkMap.getUpdatingChunkIfPresent(ChunkPos.pack(x, z));
            return holder == null ? null : holder.getChunkIfPresentUnchecked(ChunkStatus.FEATURES);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            ChunkAccess chunk = chunk(pos);
            return chunk == null ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(pos);
        }

        @Override
        public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
            ChunkAccess chunk = chunk(pos);
            return chunk == null ? null : chunk.getBlockEntity(pos);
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
