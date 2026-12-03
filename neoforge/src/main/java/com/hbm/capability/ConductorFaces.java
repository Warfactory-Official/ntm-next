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

package com.hbm.capability;

import com.hbm.blockentity.ChunkPublication;
import com.hbm.blockentity.TransitionWatch;
import com.hbm.platform.ServerEvents;
import com.hbm.util.ChunkPositionIndex;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

public final class ConductorFaces implements TransitionWatch.ChunkWatcher {
    public interface Face {
        void rearm(ServerLevel level);

        void sever();
    }

    @FunctionalInterface
    public interface Factory<F extends Face> {

        F create(BlockPos pos, @Nullable Direction side);
    }

    private static final int NULL_SIDE = 6;

    private final ServerLevel level;
    private final Long2ObjectOpenHashMap<Face[]> byPos = new Long2ObjectOpenHashMap<>();
    private final ChunkPositionIndex byChunk = new ChunkPositionIndex();

    public ConductorFaces(ServerLevel level) {
        this.level = level;
    }

    public static ConductorFaces of(ServerLevel level) {
        return ((com.hbm.interfaces.injected.ServerLevelExtension) (level)).hbm$conductorFaces();
    }

    public static void init() {
        final BiConsumer<ServerLevel, LevelChunk> callback =
                (level, chunk) -> of(level).unloaded(chunk.getPos().pack());
        ServerEvents.CHUNK_UNLOAD.add(callback);
    }

    @SuppressWarnings("unchecked")
    public <F extends Face> F issue(BlockPos pos, @Nullable Direction side, Factory<F> factory) {
        long posKey = pos.asLong();
        Face[] sides = byPos.get(posKey);
        if (sides == null) {
            byPos.put(posKey, sides = new Face[NULL_SIDE + 1]);
            byChunk.add(posKey);
        }
        int slot = side == null ? NULL_SIDE : side.ordinal();
        Face face = sides[slot];
        if (face == null) {
            sides[slot] = face = factory.create(pos.immutable(), side);
            if (serving(pos)) face.rearm(level);
        }
        return (F) face;
    }

    public void leave(long posKey) {
        Face[] sides = byPos.remove(posKey);
        if (sides == null) return;
        byChunk.remove(posKey);
        for (Face face : sides) {
            if (face != null) face.sever();
        }
    }

    @Override
    public void suspended(long chunk) {
        LongOpenHashSet positions = byChunk.get(chunk);
        if (positions == null) return;
        for (LongIterator it = positions.iterator(); it.hasNext(); ) {
            for (Face face : byPos.get(it.nextLong())) {
                if (face != null) face.sever();
            }
        }
    }

    @Override
    public void resumed(long chunk) {
        LongOpenHashSet positions = byChunk.get(chunk);
        if (positions == null) return;
        for (LongIterator it = positions.iterator(); it.hasNext(); ) {
            for (Face face : byPos.get(it.nextLong())) {
                if (face != null) face.rearm(level);
            }
        }
    }

    private void unloaded(long chunk) {
        LongOpenHashSet positions = byChunk.take(chunk);
        if (positions == null) return;
        for (LongIterator it = positions.iterator(); it.hasNext(); ) byPos.remove(it.nextLong());
    }

    private boolean serving(BlockPos pos) {
        return ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                        .hbm$publishedChunks()
                        .contains(ChunkPos.pack(pos))
                || ChunkPublication.loading(level, pos.getX() >> 4, pos.getZ() >> 4) != null;
    }
}
