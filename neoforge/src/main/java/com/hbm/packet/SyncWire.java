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
import com.hbm.platform.Platform;
import com.hbm.platform.ServerEvents;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class SyncWire {

    public static final String KEY = "hbmSync";
    public static final String FRAME_KEY = "hbmSyncFrame";
    public static final String BLOB_KEY = "hbmSyncBlob";
    public static final int INITIAL_REPUBLISHES = 1;
    public static final int INITIAL_EXTRAS = 2;
    public static final ThreadLocal<ByteBuf> SCRATCH =
            ThreadLocal.withInitial(() -> Unpooled.buffer(256));
    private static long revision;
    private static volatile boolean recipesChanged;

    private static final class Replay {
        static final boolean RECORDER =
                Platform.isModLoaded("flashback") || Platform.isModLoaded("tghindsight");
        static final boolean TIMELINE =
                Platform.isModLoaded("replaymod") || Platform.isModLoaded("tghindsight");
    }

    public static boolean replayCompat() {
        return Replay.RECORDER;
    }

    public static boolean replayTimeline() {
        return Replay.TIMELINE;
    }

    public static void invalidateRecipeInputs() {
        recipesChanged = true;
    }

    public static void beforeTick() {
        if (!recipesChanged) return;
        recipesChanged = false;
        for (ServerLevel level : ServerEvents.getCurrentServer().getAllLevels()) {
            for (Synced source :
                    ((com.hbm.interfaces.injected.ServerLevelExtension) (level)).hbm$syncSources())
                source.syncChanged(3);
        }
    }

    public static long nextRevision() {
        if (++revision <= 0) throw new IllegalStateException("Machine state revision exhausted");
        return revision;
    }

    private static final ClassValue<Integer> INITIAL_LAYOUT =
            new ClassValue<>() {
                @Override
                protected Integer computeValue(Class<?> type) {
                    return (declaredBySchema(type, "writeInitialSyncUnit", int.class, ByteBuf.class)
                                    ? INITIAL_REPUBLISHES
                                    : 0)
                            | (declaredBySchema(type, "writeInitialExtras", ByteBuf.class)
                                    ? 0
                                    : INITIAL_EXTRAS);
                }
            };

    private SyncWire() {}

    private static boolean declaredBySchema(Class<?> type, String name, Class<?>... parameters) {
        try {
            return type.getMethod(name, parameters).getDeclaringClass() == SyncUnitSchema.class;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    public static int initialLayout(Class<?> type) {
        return INITIAL_LAYOUT.get(type);
    }

    public static void retain(Synced source) {
        if (((BlockEntity) source).getLevel() instanceof ServerLevel level)
            ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                    .hbm$syncSources()
                    .add(source);
    }

    public static void release(Synced source) {
        if (((BlockEntity) source).getLevel() instanceof ServerLevel level)
            ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                    .hbm$syncSources()
                    .remove(source);
    }

    public static void resendToTracking(BlockEntity entity) {
        if (!(entity instanceof Synced synced) || !(entity.getLevel() instanceof ServerLevel level))
            return;
        BlockPos pos = entity.getBlockPos();
        var players = ChunkTrackerIndex.players(level, pos.getX() >> 4, pos.getZ() >> 4);
        for (int i = 0; i < players.size(); i++) synced.syncTo(players.get(i));
    }
}
