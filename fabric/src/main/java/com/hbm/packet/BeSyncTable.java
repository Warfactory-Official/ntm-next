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

package com.hbm.packet;

import com.hbm.blockentity.TransitionWatch;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

public final class BeSyncTable {
    private final Long2ObjectOpenHashMap<Long2ObjectOpenHashMap<Entry>> chunks =
            new Long2ObjectOpenHashMap<>();

    public BeSyncTable() {}

    public static void refresh(
            SyncUnitState.Snapshot publication,
            BlockEntity owner,
            ServerLevel level,
            BlockPos pos,
            int blockEntityType,
            int range,
            @Nullable SyncAudience audience) {
        refresh(
                publication,
                level,
                pos.getX() + 0.5,
                pos.getY() + 0.5,
                pos.getZ() + 0.5,
                owner,
                blockEntityType,
                range,
                audience);
    }

    private static void refresh(
            SyncUnitState.Snapshot publication,
            ServerLevel level,
            double targetX,
            double targetY,
            double targetZ,
            BlockEntity owner,
            int blockEntityType,
            double range,
            @Nullable SyncAudience audience) {
        int x = (int) Math.floor(targetX),
                y = (int) Math.floor(targetY),
                z = (int) Math.floor(targetZ);
        long chunkKey =
                ChunkPos.pack(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
        var positions =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                        .hbm$beSync()
                        .chunks
                        .computeIfAbsent(
                                chunkKey,
                                _ -> new Long2ObjectOpenHashMap<>());
        long key = BlockPos.asLong(x, y, z);
        Entry entry = positions.get(key);
        if (entry == null) entry = file(level, positions, key);
        if (entry.publication != publication) {
            publication.retain();
            if (entry.publication != null) entry.publication.release();
            entry.publication = publication;
        }
        entry.unitOwner = owner;
        entry.x = targetX;
        entry.y = targetY;
        entry.z = targetZ;
        entry.rangeSq = range * range;
        entry.audience = audience;
        entry.blockEntityType = blockEntityType;
        entry.inScope.clear();
        var players =
                ChunkTrackerIndex.players(
                        level,
                        SectionPos.blockToSectionCoord(x),
                        SectionPos.blockToSectionCoord(z));
        for (int i = 0; i < players.size(); i++) heal(entry, players.get(i));
    }

    public static void refreshBlob(SyncBlob blob, BlockEntity owner, int range) {
        ServerLevel level = (ServerLevel) owner.getLevel();
        BlockPos pos = owner.getBlockPos();
        long chunkKey = ChunkPos.containing(pos).pack();
        var positions =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                        .hbm$beSync()
                        .chunks
                        .computeIfAbsent(
                                chunkKey,
                                _ -> new Long2ObjectOpenHashMap<>());
        Entry entry = positions.get(pos.asLong());
        if (entry == null) {
            entry = file(level, positions, pos.asLong());
            entry.x = pos.getX() + 0.5;
            entry.y = pos.getY() + 0.5;
            entry.z = pos.getZ() + 0.5;
            entry.rangeSq = (double) range * range;
        }
        entry.audience = owner instanceof SyncAudience audience ? audience : null;
        entry.blob = blob;
        entry.blobOwner = owner;
        var players = ChunkTrackerIndex.players(level, pos.getX() >> 4, pos.getZ() >> 4);
        for (int i = 0; i < players.size(); i++) heal(entry, players.get(i));
    }

    private static Entry file(
            ServerLevel level, Long2ObjectOpenHashMap<Entry> positions, long key) {
        Entry entry = new Entry(level, key);
        positions.put(key, entry);
        ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                .hbm$transitions()
                .watch(key, entry);
        return entry;
    }

    public static void admit(BlockEntity owner, ServerPlayer player) {
        ServerLevel level = (ServerLevel) owner.getLevel();
        BlockPos pos = owner.getBlockPos();
        if (!ChunkTrackerIndex.players(level, pos.getX() >> 4, pos.getZ() >> 4).contains(player))
            return;
        var positions = positions(level, ChunkPos.containing(pos).pack());
        Entry entry = positions == null ? null : positions.get(pos.asLong());
        if (entry != null) deliver(entry, player);
    }

    public static void evict(ServerLevel level, BlockPos pos, BlockEntity owner) {
        var chunks =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level)).hbm$beSync().chunks;
        long chunkKey = ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4);
        var positions = chunks.get(chunkKey);
        if (positions == null) return;
        Entry entry = positions.get(pos.asLong());
        if (entry == null) return;
        if (entry.unitOwner == owner) {
            entry.unitOwner = null;
            if (entry.publication != null) {
                entry.publication.release();
                entry.publication = null;
            }
        }
        if (entry.blobOwner == owner) {
            entry.blobOwner = null;
            entry.blob = null;
        }
        if (entry.unitOwner == null && entry.blobOwner == null) {
            positions.remove(pos.asLong());
            ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                    .hbm$transitions()
                    .unwatch(entry.position, entry);
        }
        if (positions.isEmpty()) chunks.remove(chunkKey);
    }

    public static void pump() {
        ChunkTrackerIndex.pumpMovement();
    }

    static void playerMoved(ServerLevel level, ServerPlayer player, long chunkKey) {
        var positions = positions(level, chunkKey);
        if (positions == null) return;
        for (Entry entry : positions.values()) heal(entry, player);
    }

    static void chunkSent(ServerLevel level, ServerPlayer player, long chunkKey) {
        var positions = positions(level, chunkKey);
        if (positions == null) return;
        for (Entry entry : positions.values()) entry.inScope.add(player.getUUID());
    }

    static void chunkDropped(ServerLevel level, ServerPlayer player, long chunkKey, boolean empty) {
        var positions = positions(level, chunkKey);
        if (positions == null) return;
        if (empty) {
            TransitionWatch watch =
                    ((com.hbm.interfaces.injected.ServerLevelExtension) (level)).hbm$transitions();
            for (Entry entry : positions.values()) {
                if (entry.publication != null) entry.publication.release();
                watch.unwatch(entry.position, entry);
            }
            ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                    .hbm$beSync()
                    .chunks
                    .remove(chunkKey);
        } else {
            for (Entry entry : positions.values()) entry.inScope.remove(player.getUUID());
        }
    }

    private static Long2ObjectOpenHashMap<Entry> positions(ServerLevel level, long chunkKey) {
        return ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                .hbm$beSync()
                .chunks
                .get(chunkKey);
    }

    private static void heal(Entry entry, ServerPlayer player) {
        if (entry.blob == null && entry.inScope.contains(player.getUUID())) return;
        double dx = entry.x - player.getX(),
                dy = entry.y - player.getY(),
                dz = entry.z - player.getZ();
        if (dx * dx + dy * dy + dz * dz >= entry.rangeSq
                && (entry.audience == null || !entry.audience.includes(player))) return;
        deliver(entry, player);
    }

    private static void deliver(Entry entry, ServerPlayer player) {
        if (entry.publication != null && entry.inScope.add(player.getUUID())) {
            PacketWire.enqueueUnitSync(
                    player, entry.level, entry.position, entry.blockEntityType, entry.publication);
        }
        if (entry.blob != null) entry.blob.enqueue(entry.level, player);
    }

    private static final class Entry implements TransitionWatch.Watcher {
        final ObjectOpenHashSet<UUID> inScope = new ObjectOpenHashSet<>(4);
        final ServerLevel level;
        final long position;
        double x, y, z, rangeSq;
        SyncAudience audience;
        int blockEntityType;
        SyncUnitState.Snapshot publication;
        SyncBlob blob;
        BlockEntity unitOwner;
        BlockEntity blobOwner;

        Entry(ServerLevel level, long position) {
            this.level = level;
            this.position = position;
        }

        @Override
        public void gone(BlockEntity be, boolean expired) {
            if (expired) return;
            audience = null;
            blob = null;
        }
    }
}
