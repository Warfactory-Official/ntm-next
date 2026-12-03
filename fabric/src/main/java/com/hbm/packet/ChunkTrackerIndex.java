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

import com.hbm.blockentity.Synced;
import com.hbm.platform.ServerEvents;
import com.hbm.util.Frame;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongConsumer;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class ChunkTrackerIndex {
    @Frame private static ServerPlayer initialRecipient;

    private ChunkTrackerIndex() {}

    public static List<ServerPlayer> players(ServerLevel level, int chunkX, int chunkZ) {
        var players =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                        .hbm$chunkTrackers()
                        .get(ChunkPos.pack(chunkX, chunkZ));
        return players == null ? List.of() : players;
    }

    public static boolean isTracked(ServerLevel level, int chunkX, int chunkZ) {
        return !players(level, chunkX, chunkZ).isEmpty();
    }

    public static void beginInitial(ServerPlayer player) {
        assert initialRecipient == null;
        initialRecipient = player;
    }

    public static void beginInitial(ServerPlayer player, long chunkKey) {
        beginInitial(player);
        PacketWire.dropSyncChunk(player.level(), player, chunkKey);
        sent(player).dropReceipts(chunkKey);
    }

    public static void endInitial() {
        initialRecipient = null;
    }

    public static void initialSnapshot(
            BlockEntity be, SyncUnitState.Snapshot publication, boolean shared) {
        if (initialRecipient == null) return;
        ((com.hbm.interfaces.injected.SyncRecipient) (initialRecipient))
                .hbm$syncSent()
                .record(
                        be.getBlockPos().asLong(),
                        shared ? publication.revision() : -publication.revision());
    }

    static long revision(ServerPlayer player, long position) {
        Sent sent = ((com.hbm.interfaces.injected.SyncRecipient) (player)).hbm$syncSent();
        return sent == null ? 0 : sent.revisions.get(position);
    }

    static void dispatched(ServerPlayer player, long position, long revision) {
        Sent sent = ((com.hbm.interfaces.injected.SyncRecipient) (player)).hbm$syncSent();
        if (sent != null) sent.record(position, revision);
    }

    public static void snapshotSent(ServerPlayer player, BlockEntity be, long revision) {
        dispatched(player, be.getBlockPos().asLong(), revision);
    }

    public static boolean canRepair(ServerPlayer player, long chunkKey) {
        Sent sent = ((com.hbm.interfaces.injected.SyncRecipient) (player)).hbm$syncSent();
        if (sent == null || !sent.chunks.contains(chunkKey)) return false;
        long tick = player.level().getGameTime();
        if (sent.repairTick != tick) {
            sent.repairTick = tick;
            sent.repairs = 0;
        }
        return sent.repairs++ < 32;
    }

    public static void initialBlob(BlockEntity be, long revision) {
        if (initialRecipient != null)
            blobDispatched(initialRecipient, be.getBlockPos().asLong(), revision);
    }

    static long blobRevision(ServerPlayer player, long position) {
        Sent sent = ((com.hbm.interfaces.injected.SyncRecipient) (player)).hbm$syncSent();
        return sent == null || sent.blobs == null ? 0 : sent.blobs.get(position);
    }

    static void blobDispatched(ServerPlayer player, long position, long revision) {
        Sent sent = ((com.hbm.interfaces.injected.SyncRecipient) (player)).hbm$syncSent();
        if (sent == null) return;
        if (sent.blobs == null) sent.blobs = new Long2LongOpenHashMap();
        if (sent.blobs.put(position, revision) == 0 && !sent.revisions.containsKey(position))
            sent.recordPosition(position);
    }

    public static void onChunkSent(ServerLevel level, ServerPlayer player, long chunkKey) {
        PacketWire.dropSyncChunk(level, player, chunkKey);
        Sent sent = sent(player);
        if (sent.chunks.add(chunkKey)) {
            var players =
                    ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                            .hbm$chunkTrackers()
                            .computeIfAbsent(
                                    chunkKey, _ -> new ObjectArrayList<>(2));
            players.add(player);
            if (players.size() == 1) watching(level, chunkKey, true);
        }
        BeSyncTable.chunkSent(level, player, chunkKey);
    }

    private static Sent sent(ServerPlayer player) {
        Sent sent = ((com.hbm.interfaces.injected.SyncRecipient) (player)).hbm$syncSent();
        if (sent == null)
            ((com.hbm.interfaces.injected.SyncRecipient) (player))
                    .hbm$setSyncSent(sent = new Sent(player));
        return sent;
    }

    public static void onChunkDropped(ServerLevel level, ServerPlayer player, long chunkKey) {
        Sent sent = ((com.hbm.interfaces.injected.SyncRecipient) (player)).hbm$syncSent();
        if (sent == null || !sent.chunks.remove(chunkKey)) return;
        dropKnownChunk(level, player, chunkKey, sent);
        if (sent.chunks.isEmpty())
            ((com.hbm.interfaces.injected.SyncRecipient) (player)).hbm$setSyncSent(null);
    }

    private static void dropKnownChunk(
            ServerLevel level, ServerPlayer player, long chunkKey, Sent sent) {
        sent.dropReceipts(chunkKey);
        PacketWire.dropSyncChunk(level, player, chunkKey);
        var chunks =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level)).hbm$chunkTrackers();
        var players = chunks.get(chunkKey);
        players.remove(player);
        BeSyncTable.chunkDropped(level, player, chunkKey, players.isEmpty());
        if (players.isEmpty()) {
            chunks.remove(chunkKey);
            watching(level, chunkKey, false);
        }
    }

    private static void watching(ServerLevel level, long key, boolean watched) {
        var chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
        if (chunk != null)
            for (var be : chunk.getBlockEntities().values()) {
                if (be instanceof Synced synced) synced.syncWatching(watched);
            }
    }

    static void pumpMovement() {
        for (ServerPlayer player : ServerEvents.getCurrentServer().getPlayerList().getPlayers()) {
            Sent sent = ((com.hbm.interfaces.injected.SyncRecipient) (player)).hbm$syncSent();
            if (sent != null) sent.move();
        }
    }

    public static void forget(ServerPlayer player, ServerLevel level) {
        PacketWire.forget(player);
        Sent sent = ((com.hbm.interfaces.injected.SyncRecipient) (player)).hbm$syncSent();
        if (sent == null) return;
        ((com.hbm.interfaces.injected.SyncRecipient) (player)).hbm$setSyncSent(null);
        var chunks = sent.chunks.iterator();
        while (chunks.hasNext()) dropKnownChunk(level, player, chunks.nextLong(), sent);
    }

    public static final class Sent implements LongConsumer {
        final ServerPlayer player;
        final LongOpenHashSet chunks = new LongOpenHashSet();
        final Long2LongOpenHashMap revisions = new Long2LongOpenHashMap();
        Long2LongOpenHashMap blobs;
        final Long2ObjectOpenHashMap<LongArrayList> positions = new Long2ObjectOpenHashMap<>();
        double x = Double.NaN, y, z;
        long repairTick = Long.MIN_VALUE;
        int repairs;

        Sent(ServerPlayer player) {
            this.player = player;
        }

        void dropReceipts(long chunkKey) {
            var members = positions.remove(chunkKey);
            if (members == null) return;
            for (int i = 0; i < members.size(); i++) {
                long pos = members.getLong(i);
                revisions.remove(pos);
                if (blobs != null) blobs.remove(pos);
            }
        }

        void record(long pos, long revision) {
            if (revisions.put(pos, revision) == 0 && (blobs == null || !blobs.containsKey(pos)))
                recordPosition(pos);
        }

        void recordPosition(long pos) {
            long chunk = ChunkPos.pack(BlockPos.getX(pos) >> 4, BlockPos.getZ(pos) >> 4);
            positions.computeIfAbsent(chunk, ignored -> new LongArrayList()).add(pos);
        }

        void move() {
            double nextX = player.getX(), nextY = player.getY(), nextZ = player.getZ();
            if (x == nextX && y == nextY && z == nextZ) return;
            x = nextX;
            y = nextY;
            z = nextZ;
            if (PacketWire.extendedChunkCache()) {
                var held = chunks.iterator();
                while (held.hasNext()) {
                    long key = held.nextLong();
                    if (!player.getChunkTrackingView()
                            .contains(ChunkPos.getX(key), ChunkPos.getZ(key))) {
                        held.remove();
                        dropKnownChunk(player.level(), player, key, this);
                    } else accept(key);
                }
            } else chunks.forEach(this);
        }

        @Override
        public void accept(long chunkKey) {
            BeSyncTable.playerMoved(player.level(), player, chunkKey);
        }
    }
}
