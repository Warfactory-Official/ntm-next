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

import com.hbm.blockentity.TransitionWatch;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.platform.ResidentLookup;
import com.hbm.platform.ServerEvents;
import com.hbm.util.ChunkPositionIndex;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

public final class ResolvedCapCache {

    private final Long2ObjectOpenHashMap<Bucket> byPos = new Long2ObjectOpenHashMap<>();
    private final ChunkPositionIndex byChunk = new ChunkPositionIndex();
    private final ResidentLookup.Index lookups = new ResidentLookup.Index();

    public static ResolvedCapCache of(ServerLevel level) {
        return ((com.hbm.interfaces.injected.ServerLevelExtension) (level)).hbm$resolvedCaps();
    }

    public static void init() {
        final BiConsumer<ServerLevel, LevelChunk> callback =
                (level, chunk) -> of(level).onChunkUnload(chunk.getPos().pack());
        ServerEvents.CHUNK_UNLOAD.add(callback);
    }

    public ResidentLookup.Index lookups() {
        return lookups;
    }

    public void onChunkUnload(long chunkKey) {
        lookups.invalidateChunk(chunkKey);
        LongOpenHashSet positions = byChunk.take(chunkKey);
        if (positions == null) return;
        for (LongIterator it = positions.iterator(); it.hasNext(); ) {
            Bucket bucket = byPos.remove(it.nextLong());
            for (int i = 0; i < bucket.size; i++) unwatch(bucket.entries[i]);
        }
    }

    public static final Object REFUSED = new Object();

    public @Nullable Object serve(
            BlockPos pos,
            BlockState state,
            @Nullable Object context,
            Direction side,
            NtmCapabilities.CapRole role,
            int passivePlane) {
        int slot = slot(side, role, passivePlane);
        if (slot < 0) return null;
        Bucket bucket = byPos.get(pos.asLong());
        if (bucket == null) return null;
        Entry entry = bucket.find(slot);
        if (entry == null) return null;
        if (state == entry.queriedState && entry.anchor.getBlockState() == entry.coreState) {
            return MachineCaps.accepts(entry.anchor, context, role) ? entry.value : REFUSED;
        }
        evict(entry);
        return null;
    }

    public <T> void arm(
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            Direction side,
            Class<T> type,
            NtmCapabilities.CapRole role,
            int passivePlane,
            T value,
            BlockEntity anchor) {
        int slot = slot(side, role, passivePlane);
        if (slot < 0) return;
        BlockPos at = anchor.getBlockPos();
        if (MultiblockCoreBlock.readableChunk(level, at.getX(), at.getZ()) == null) return;
        long posKey = pos.asLong();
        Entry entry = new Entry(posKey, slot, value, anchor, anchor.getBlockState(), state);
        Entry replaced =
                byPos.computeIfAbsent(posKey, _ -> new Bucket()).put(entry);
        if (replaced != null) unwatch(replaced);
        byChunk.add(posKey);
        ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                .hbm$transitions()
                .watch(at.asLong(), entry);
    }

    public boolean isArmed(BlockPos pos) {
        Bucket bucket = byPos.get(pos.asLong());
        return bucket != null && bucket.size > 0;
    }

    private void evict(Entry entry) {
        unwatch(entry);
        Bucket bucket = byPos.get(entry.posKey);
        bucket.remove(entry.slot);
        if (bucket.size == 0) {
            byPos.remove(entry.posKey);
            byChunk.remove(entry.posKey);
        }
    }

    private static void unwatch(Entry entry) {
        BlockEntity anchor = entry.anchor;
        ((com.hbm.interfaces.injected.ServerLevelExtension) (((ServerLevel) anchor.getLevel())))
                .hbm$transitions()
                .unwatch(anchor.getBlockPos().asLong(), entry);
    }

    private static int slot(Direction side, NtmCapabilities.CapRole role, int passivePlane) {
        int typeIndex =
                switch (role) {
                    case POWER_IN -> 0;
                    case POWER_OUT -> 1;
                    case FLUID_IN -> 2;
                    case FLUID_OUT -> 3;
                };
        int planeIndex =
                switch (passivePlane) {
                    case MultiblockCoreBlock.PASSIVE_NONE -> 0;
                    case MultiblockCoreBlock.PASSIVE_POWER_IN -> 1;
                    case MultiblockCoreBlock.PASSIVE_FLUID_IN -> 2;
                    default -> -1;
                };
        if (planeIndex < 0) return -1;
        return side.ordinal() | (typeIndex << 3) | (planeIndex << 5);
    }

    private final class Entry implements TransitionWatch.Watcher {

        final long posKey;
        final int slot;
        final Object value;
        final BlockEntity anchor;
        final BlockState coreState;
        final BlockState queriedState;

        Entry(
                long posKey,
                int slot,
                Object value,
                BlockEntity anchor,
                BlockState coreState,
                BlockState queriedState) {
            this.posKey = posKey;
            this.slot = slot;
            this.value = value;
            this.anchor = anchor;
            this.coreState = coreState;
            this.queriedState = queriedState;
        }

        @Override
        public void gone(BlockEntity be, boolean expired) {
            evict(this);
        }
    }

    private static final class Bucket {

        private Entry[] entries = new Entry[2];
        private int size;

        @Nullable Entry find(int slot) {
            for (int i = 0; i < size; i++) {
                if (entries[i].slot == slot) return entries[i];
            }
            return null;
        }

        @Nullable Entry put(Entry entry) {
            for (int i = 0; i < size; i++) {
                if (entries[i].slot == entry.slot) {
                    Entry replaced = entries[i];
                    entries[i] = entry;
                    return replaced;
                }
            }
            if (size == entries.length) {
                Entry[] grown = new Entry[entries.length * 2];
                System.arraycopy(entries, 0, grown, 0, size);
                entries = grown;
            }
            entries[size++] = entry;
            return null;
        }

        void remove(int slot) {
            for (int i = 0; i < size; i++) {
                if (entries[i].slot == slot) {
                    entries[i] = entries[--size];
                    entries[size] = null;
                    return;
                }
            }
        }
    }
}
