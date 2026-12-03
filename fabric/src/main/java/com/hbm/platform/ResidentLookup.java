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

package com.hbm.platform;

import com.hbm.blockentity.TransitionWatch;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.capability.ResolvedCapCache;
import com.hbm.util.ChunkPositionIndex;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

public abstract class ResidentLookup<T> implements BlockLookupCache<T>, TransitionWatch.Watcher {

    protected final ServerLevel level;
    protected final BlockPos pos;
    private final Object token;
    private final @Nullable Object context;
    private @Nullable T memo;

    protected ResidentLookup(
            ServerLevel level, BlockPos pos, Object token, @Nullable Object context) {
        this.level = level;
        this.pos = pos.immutable();
        this.token = token;
        this.context = context;
    }

    protected abstract @Nullable T lookup();

    protected abstract @Nullable T fresh(T found);

    @Override
    public final @Nullable T find() {
        T cached = memo;
        if (cached != null) return cached;
        T found = lookup();
        if (found == null) return null;
        if (!(found instanceof BlockEntity be)) return fresh(found);
        BlockPos at = be.getBlockPos();
        if (be.isRemoved()
                || MultiblockCoreBlock.readableChunk(level, at.getX(), at.getZ()) == null)
            return null;
        memo = found;
        ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                .hbm$transitions()
                .watch(at.asLong(), this);
        ResolvedCapCache.of(level).lookups().file(this);
        return found;
    }

    public final void invalidate() {
        if (memo == null) return;
        forget();
        ResolvedCapCache.of(level).lookups().leave(this);
    }

    @Override
    public final void gone(BlockEntity be, boolean expired) {
        invalidate();
    }

    private void forget() {
        BlockEntity be = (BlockEntity) memo;
        memo = null;
        ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                .hbm$transitions()
                .unwatch(be.getBlockPos().asLong(), this);
    }

    public static final class Index {

        private final Long2ObjectOpenHashMap<ArrayList<ResidentLookup<?>>> byPos =
                new Long2ObjectOpenHashMap<>();
        private final ChunkPositionIndex byChunk = new ChunkPositionIndex();

        @SuppressWarnings("unchecked")
        public <T> @Nullable ResidentLookup<T> find(
                BlockPos pos, Object token, @Nullable Object context) {
            ArrayList<ResidentLookup<?>> filed = byPos.get(pos.asLong());
            if (filed == null) return null;
            for (int i = 0, size = filed.size(); i < size; i++) {
                ResidentLookup<?> lookup = filed.get(i);
                if (lookup.token == token && Objects.equals(lookup.context, context))
                    return (ResidentLookup<T>) lookup;
            }
            return null;
        }

        public void invalidate(long posKey) {
            ArrayList<ResidentLookup<?>> filed = byPos.remove(posKey);
            if (filed == null) return;
            byChunk.remove(posKey);
            for (int i = filed.size() - 1; i >= 0; i--) filed.get(i).forget();
        }

        public void invalidateChunk(long chunkKey) {
            LongOpenHashSet positions = byChunk.take(chunkKey);
            if (positions == null) return;
            for (LongIterator it = positions.iterator(); it.hasNext(); ) {
                ArrayList<ResidentLookup<?>> filed = byPos.remove(it.nextLong());
                for (int i = filed.size() - 1; i >= 0; i--) filed.get(i).forget();
            }
        }

        private void file(ResidentLookup<?> lookup) {
            long posKey = lookup.pos.asLong();
            ArrayList<ResidentLookup<?>> filed = byPos.get(posKey);
            if (filed == null) {
                byPos.put(posKey, filed = new ArrayList<>(2));
                byChunk.add(posKey);
            }
            filed.add(lookup);
        }

        private void leave(ResidentLookup<?> lookup) {
            long posKey = lookup.pos.asLong();
            ArrayList<ResidentLookup<?>> filed = byPos.get(posKey);
            filed.remove(lookup);
            if (filed.isEmpty()) {
                byPos.remove(posKey);
                byChunk.remove(posKey);
            }
        }
    }
}
