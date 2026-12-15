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

package com.hbm.fabric.integration.bulk;

import com.hbm.world.bulk.BulkAction;
import com.hbm.world.bulk.BulkPasteSessions;
import com.hbm.world.bulk.BulkSession;
import com.hbm.world.bulk.BulkSnapshot;
import com.moulberry.axiom.AxiomServer;
import com.moulberry.axiom.utils.IntMatrix;
import com.moulberry.axiom.world_modification.BlockBuffer;
import com.moulberry.axiom.world_modification.CompressedBlockEntity;
import com.moulberry.axiom.world_modification.ServerChunkLoadProvider.ChunkProcessHandler;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.io.ByteArrayOutputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

public final class AxiomBulkData {
    public static final short HEADER = -1;

    private AxiomBulkData() {}

    public static CompressedBlockEntity transform(CompressedBlockEntity data, IntMatrix matrix) {
        var tag = data.decompress(null);
        if (!tag.contains(BulkSnapshot.KEY)) return data;
        return CompressedBlockEntity.compress(
                BulkSnapshot.transform(
                        tag,
                        p ->
                                new BlockPos(
                                        matrix.transformX(p.getX(), p.getY(), p.getZ()),
                                        matrix.transformY(p.getX(), p.getY(), p.getZ()),
                                        matrix.transformZ(p.getX(), p.getY(), p.getZ()))),
                new ByteArrayOutputStream());
    }

    public static ChunkProcessHandler paste(
            ChunkProcessHandler handler, BlockBuffer buffer, @Nullable ServerPlayer player) {
        long session = 0;
        var sections = new IntArrayList();
        if (player != null) {
            var limiter = AxiomServer.getBlockEntityDecompressionLimiter(player);
            for (var data : buffer.blockEntities().values()) {
                var header = data.get(HEADER);
                if (header == null) continue;
                var tag = header.decompress(limiter);
                if (!tag.contains("hbm_session")) continue;
                long id = tag.getLongOr("hbm_session", 0);
                if (session != 0 && session != id)
                    throw new IllegalArgumentException("Mixed Axiom bulk actions");
                session = id;
                sections.add(tag.getIntOr("hbm_section", 0));
            }
        }
        return session == 0
                ? new Paste(handler, new BulkSession(), null, 0, new int[0])
                : new Paste(
                        handler,
                        BulkPasteSessions.session(player, session),
                        player,
                        session,
                        sections.toIntArray());
    }

    private record Paste(
            ChunkProcessHandler handler,
            BulkSession bulk,
            @Nullable ServerPlayer source,
            long session,
            int[] sections)
            implements ChunkProcessHandler {
        @Override
        public void processChunk(
                @Nullable ServerPlayer player, long now, ChunkPos pos, @Nullable LevelChunk chunk) {
            try (var _ = BulkAction.begin(bulk)) {
                handler.processChunk(player, now, pos, chunk);
            }
        }

        @Override
        public void beforeWait(@Nullable ServerPlayer player, long now) {
            handler.beforeWait(player, now);
        }

        @Override
        public void done(@Nullable ServerPlayer player, long now) {
            handler.done(player, now);
            if (session == 0) return;
            for (int section : sections) BulkPasteSessions.received(source, session, section);
            BulkPasteSessions.complete(source, session);
        }
    }
}
